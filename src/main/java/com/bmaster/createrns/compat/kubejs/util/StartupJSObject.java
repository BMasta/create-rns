package com.bmaster.createrns.compat.kubejs.util;

import dev.latvian.mods.rhino.*;
import dev.latvian.mods.rhino.util.CustomJavaToJsWrapper;
import net.minecraft.MethodsReturnNonnullByDefault;

import javax.annotation.ParametersAreNonnullByDefault;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.*;
import java.util.stream.Collectors;

/// Shared JavaScript boundary for our startup events and builders. Java callers use the methods directly.
@ParametersAreNonnullByDefault
@MethodsReturnNonnullByDefault
public final class StartupJSObject {
    private static final ThreadLocal<KubeSourceLine> ACTIVE_CALL_SOURCE = new ThreadLocal<>();
    private static final ClassValue<List<Method>> JS_METHODS = new ClassValue<>() {
        @Override
        protected List<Method> computeValue(Class<?> type) {
            // getMethods selects the overriding implementation, so an override must opt in again.
            return Arrays.stream(type.getMethods())
                    .filter(method -> method.isAnnotationPresent(JSMethod.class))
                    .filter(method -> !Modifier.isStatic(method.getModifiers()) && !method.isBridge())
                    .sorted(Comparator.comparing(Method::toGenericString))
                    .toList();
        }
    };

    private final Owner owner;
    private final String eventName;
    private final String creationMethods;
    private KubeSourceLine creationSource = KubeSourceLine.UNKNOWN;

    StartupJSObject(Owner owner, String eventName, String creationMethods) {
        this.owner = owner;
        this.eventName = eventName;
        this.creationMethods = creationMethods;
    }

    public KubeSourceLine creationSource() {
        return creationSource;
    }

    KubeSourceLine errorSource() {
        var active = ACTIVE_CALL_SOURCE.get();
        return active == null || active.isUnknown() ? creationSource : active;
    }

    private Scriptable convertJavaToJs(Context cx, Scriptable scope, Class<?> staticType) {
        return new JSObject(cx, scope, owner, staticType);
    }

    public interface Owner extends CustomJavaToJsWrapper {
        StartupJSObject jsObject();

        default KubeSourceLine creationSource() {
            return jsObject().creationSource();
        }

        @Override
        default Scriptable convertJavaToJs(Context cx, Scriptable scope, Class<?> staticType) {
            return jsObject().convertJavaToJs(cx, scope, staticType);
        }
    }

    private static final class JSObject extends NativeJavaObject {
        private final Map<String, BaseFunction> functions = new LinkedHashMap<>();
        private final Set<String> methodNames = new LinkedHashSet<>();

        private JSObject(Context cx, Scriptable scope, Owner object, Class<?> type) {
            super(scope, object, type, cx);
            var groups = new LinkedHashMap<String, List<NativeJavaMethod>>();
            for (var method : JS_METHODS.get(object.getClass())) {
                var delegate = new NativeJavaMethod(method, method.getName());
                groups.computeIfAbsent(method.getName(), ignored -> new ArrayList<>()).add(delegate);
                var signature = Arrays.stream(method.getParameterTypes())
                        .map(JavaMembers::javaSignature).collect(Collectors.joining(",", "(", ")"));
                functions.put(method.getName() + signature, new JSFunction(cx, scope, object.getClass(), delegate));
            }
            for (var entry : groups.entrySet()) {
                var overloads = entry.getValue();
                // These are private delegates, never Rhino's shared cached method groups.
                var delegate = new NativeJavaMethod((Method) overloads.get(0).methods[0].executable,
                        entry.getKey());
                delegate.methods = overloads.stream().flatMap(method -> Arrays.stream(method.methods))
                        .toArray(MemberBox[]::new);
                functions.put(entry.getKey(), new JSFunction(cx, scope, object.getClass(), delegate));
                methodNames.add(entry.getKey());
            }
        }

        @Override
        protected void initMembers(Context cx, Scriptable scope) {
            // Do not expose reflected fields, bean properties, Object methods, or unannotated overloads.
        }

        @Override
        public Object get(Context cx, String name, Scriptable start) {
            return functions.containsKey(name) ? functions.get(name) : Scriptable.NOT_FOUND;
        }

        @Override
        public boolean has(Context cx, String name, Scriptable start) {
            return functions.containsKey(name);
        }

        @Override
        public Object[] getIds(Context cx) {
            return methodNames.toArray();
        }

        @Override
        public Object get(Context cx, int index, Scriptable start) {
            return Scriptable.NOT_FOUND;
        }

        @Override
        public Object get(Context cx, Symbol symbol, Scriptable start) {
            return Scriptable.NOT_FOUND;
        }

        @Override
        public boolean has(Context cx, Symbol symbol, Scriptable start) {
            return false;
        }

        @Override
        public void put(Context cx, String name, Scriptable start, Object value) {
            throw Context.reportRuntimeError("Startup builder members are read-only: " + name, cx);
        }

        @Override
        public void put(Context cx, int index, Scriptable start, Object value) {
            put(cx, Integer.toString(index), start, value);
        }

        @Override
        public void put(Context cx, Symbol symbol, Scriptable start, Object value) {
            put(cx, symbol.toString(), start, value);
        }

        @Override
        public void delete(Context cx, String name) {
            // Match native Java objects: script deletion cannot remove Java members.
        }
    }

    private static final class JSFunction extends BaseFunction {
        private final Class<?> receiverType;
        private final NativeJavaMethod delegate;

        private JSFunction(Context cx, Scriptable scope, Class<?> receiverType, NativeJavaMethod delegate) {
            super(scope, ScriptableObject.getFunctionPrototype(scope, cx));
            this.receiverType = receiverType;
            this.delegate = delegate;
        }

        @Override
        public String getFunctionName() {
            return delegate.getFunctionName();
        }

        @Override
        public int getArity() {
            return delegate.getArity();
        }

        @Override
        public int getLength() {
            return delegate.getLength();
        }

        @Override
        public Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args) {
            for (var receiver = thisObj; receiver != null; receiver = receiver.getPrototype(cx)) {
                if (!(receiver instanceof Wrapper wrapper)
                        || !(wrapper.unwrap() instanceof Owner object)
                        || object.getClass() != receiverType) continue;

                var jsObject = object.jsObject();
                var coarse = KubeSourceLine.of(cx);
                var source = KubeSourceLine.startupMethodCall(
                        coarse, jsObject.eventName, jsObject.creationMethods, getFunctionName());
                var previous = ACTIVE_CALL_SOURCE.get();
                ACTIVE_CALL_SOURCE.set(source);
                try {
                    var result = selectDelegate(cx, args).call(cx, scope, thisObj, args);
                    if (!(object instanceof StartupKubeBuilder)
                            && Wrapper.unwrapped(result) instanceof StartupKubeBuilder builder) {
                        var created = builder.jsObject();
                        if (created.creationSource.isUnknown()) {
                            created.creationSource = KubeSourceLine.startupBuilderStart(
                                    coarse, jsObject.eventName, jsObject.creationMethods);
                        }
                    }
                    return result;
                } catch (RuntimeException exception) {
                    if (object instanceof StartupKubeBuilder builder) builder.invalidate();
                    Throwable cause = exception;
                    while (cause instanceof WrappedException wrapped) cause = wrapped.getWrappedException();
                    var errorSource = jsObject.errorSource();
                    var error = cause instanceof KubeStartupException kubeError ? kubeError.source(errorSource)
                            : new KubeStartupException(cause.getMessage(), cause).source(errorSource);
                    throw Context.throwAsScriptRuntimeEx(error, cx);
                } finally {
                    if (previous == null) ACTIVE_CALL_SOURCE.remove();
                    else ACTIVE_CALL_SOURCE.set(previous);
                }
            }
            throw Context.reportRuntimeError("Invalid receiver for " + getFunctionName(), cx);
        }

        private NativeJavaMethod selectDelegate(Context cx, Object[] args) {
            if (delegate.methods.length < 2 || Arrays.stream(args).noneMatch(Function.class::isInstance)) return delegate;

            // Rhino ranks arrow functions as easier to convert to int than to a functional interface.
            // Prefer applicable callback overloads, leaving their argument conversion and ambiguity checks to Rhino.
            var callbacks = new ArrayList<MemberBox>();
            for (var method : delegate.methods) {
                var parameters = method.executable.getParameterTypes();
                if (method.executable.isVarArgs() || parameters.length != args.length) continue;

                boolean applicable = true;
                for (int i = 0; i < args.length; i++) {
                    var type = parameters[i];
                    boolean functional = type.isInterface() && (type.isAnnotationPresent(FunctionalInterface.class)
                            || Arrays.stream(type.getMethods()).filter(m -> Modifier.isAbstract(m.getModifiers())).count() == 1);
                    if ((args[i] instanceof Function && !functional) || !NativeJavaObject.canConvert(cx, args[i], type)) {
                        applicable = false;
                        break;
                    }
                }
                if (applicable) callbacks.add(method);
            }
            if (callbacks.isEmpty()) return delegate;

            // Keep the original method group and its overload cache intact for subsequent legacy calls.
            var selected = new NativeJavaMethod((Method) callbacks.get(0).executable, getFunctionName());
            selected.methods = callbacks.toArray(MemberBox[]::new);
            return selected;
        }
    }
}
