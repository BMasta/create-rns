package com.bmaster.createrns.compat.kubejs.util;

import java.lang.annotation.*;

/**
 * Exposes a public instance method of a {@link StartupJSObject.Owner} and attributes failures to its script call.
 * Each overload and overriding implementation must opt in separately. All other Java members stay hidden.
 * JavaScript functions prefer compatible fixed-arity overloads with functional-interface parameters.
 * Builder calls that throw a runtime exception also invalidate the builder. Direct Java calls are unaffected.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface JSMethod {
}
