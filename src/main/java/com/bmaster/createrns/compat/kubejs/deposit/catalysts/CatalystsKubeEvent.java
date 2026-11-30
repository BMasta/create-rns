package com.bmaster.createrns.compat.kubejs.deposit.catalysts;

import com.bmaster.createrns.CreateRNS;
import com.bmaster.createrns.RNSDeposits;
import com.bmaster.createrns.RNSTags.RNSBlockTags;
import com.bmaster.createrns.compat.kubejs.util.JSMethod;
import com.bmaster.createrns.compat.kubejs.util.StartupJSObject;
import com.bmaster.createrns.compat.kubejs.util.StartupKubeBuilder;
import com.bmaster.createrns.data.deposit.DepositResources;
import com.bmaster.createrns.util.codec.ResourceOrTagLocation;
import dev.latvian.mods.kubejs.event.KubeStartupEvent;
import dev.latvian.mods.kubejs.typings.Info;
import net.minecraft.MethodsReturnNonnullByDefault;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.ParametersAreNonnullByDefault;
import java.util.*;

@MethodsReturnNonnullByDefault
@ParametersAreNonnullByDefault
public class CatalystsKubeEvent extends StartupJSObject implements KubeStartupEvent {
    private final Map<ResourceLocation, CatalystKubeBuilder> createdById = new LinkedHashMap<>();
    private final List<CatalystKubeBuilder> created = new ArrayList<>();

    public CatalystsKubeEvent() {
        super("rnsCatalysts", "create");
    }

    @Info("""
            Creates a new catalyst (like overclocked or resonance).
            """)
    @JSMethod
    public CatalystKubeBuilder create(String catalystId) {
        var id = ResourceLocation.parse(catalystId);
        if (createdById.containsKey(id)) {
            throw new IllegalStateException("Duplicate KubeJS catalyst id: " + catalystId);
        }

        var builder = new CatalystKubeBuilder(id, this::isUnknownCatalyst);
        createdById.put(id, builder);
        created.add(builder);
        return builder;
    }

    public List<CatalystKubeBuilder> created() {
        return List.copyOf(created);
    }

    public void assertValid() {
        created.forEach(StartupKubeBuilder::isValid);
    }

    public void gatherResources(DepositResources resources) {
        var attachmentBlocks = new LinkedHashSet<ResourceOrTagLocation>();
        var mineHeadMaterialBlocks = new LinkedHashSet<ResourceOrTagLocation>();
        for (var catalyst : created) {
            if (!catalyst.isValid()) continue;
            catalyst.gatherResources(resources);
            attachmentBlocks.addAll(catalyst.attachmentBlocks());
            mineHeadMaterialBlocks.addAll(catalyst.mineHeadMaterialBlocks());
        }
        // Requirements may reference the destination tag itself; do not generate recursive tag membership.
        attachmentBlocks.remove(ResourceOrTagLocation.ofTag(RNSBlockTags.MINER_ATTACHMENTS.location()));
        mineHeadMaterialBlocks.remove(ResourceOrTagLocation.ofTag(RNSBlockTags.MINE_HEAD_MATERIALS.location()));
        if (!attachmentBlocks.isEmpty()) {
            var entries = attachmentBlocks.stream().sorted(Comparator.comparing(ResourceOrTagLocation::encode)).toList();
            resources.blockTags.add(new DepositResources.BlockTag(RNSBlockTags.MINER_ATTACHMENTS.location(), entries, false));
        }
        if (!mineHeadMaterialBlocks.isEmpty()) {
            var entries = mineHeadMaterialBlocks.stream().sorted(Comparator.comparing(ResourceOrTagLocation::encode)).toList();
            resources.blockTags.add(new DepositResources.BlockTag(RNSBlockTags.MINE_HEAD_MATERIALS.location(), entries, false));
        }
    }

    private boolean isUnknownCatalyst(ResourceLocation id) {
        if (RNSDeposits.CATALYSTS.contains(id) || createdById.containsKey(id)) return false;

        return id.getNamespace().equals(CreateRNS.ID) || createdById.keySet().stream()
                .anyMatch(createdId -> createdId.getNamespace().equals(id.getNamespace()));
    }
}
