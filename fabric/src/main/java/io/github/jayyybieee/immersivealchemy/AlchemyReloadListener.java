package io.github.jayyybieee.immersivealchemy;

import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.PreparableReloadListener;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.profiling.ProfilerFiller;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public record AlchemyReloadListener(ResourceLocation id, PreparableReloadListener delegate)
        implements IdentifiableResourceReloadListener {
    @Override
    public ResourceLocation getFabricId() {
        return id;
    }

    @Override
    public CompletableFuture<Void> reload(PreparationBarrier barrier, ResourceManager resources,
                                          ProfilerFiller preparationProfiler, ProfilerFiller reloadProfiler,
                                          Executor preparationExecutor, Executor reloadExecutor) {
        return delegate.reload(barrier, resources, preparationProfiler, reloadProfiler, preparationExecutor, reloadExecutor);
    }
}
