package fr.phylisium.betterModelsSpells.testsupport;

import kr.toxicity.model.api.animation.AnimationModifier;
import kr.toxicity.model.api.bone.RenderedBone;
import kr.toxicity.model.api.data.renderer.ModelRenderer;
import kr.toxicity.model.api.entity.BaseEntity;
import kr.toxicity.model.api.platform.PlatformEntity;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.TrackerModifier;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.function.Consumer;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public final class FakeModel {
    public final ModelRenderer renderer = mock(ModelRenderer.class);
    public final EntityTracker tracker = mock(EntityTracker.class);
    public final BaseEntity sourceEntity = mock(BaseEntity.class);
    public final RenderedBone bone = mock(RenderedBone.class);

    @SuppressWarnings("unchecked")
    public FakeModel() {
        when(renderer.getOrCreate(any(PlatformEntity.class), any(TrackerModifier.class), any())).thenAnswer(inv -> {
            inv.<Consumer<EntityTracker>>getArgument(2).accept(tracker);
            return tracker;
        });
        when(renderer.getOrCreate(any(PlatformEntity.class))).thenReturn(tracker);
        when(renderer.create(any(PlatformEntity.class), any(TrackerModifier.class), any())).thenAnswer(inv -> {
            inv.<Consumer<EntityTracker>>getArgument(2).accept(tracker);
            return tracker;
        });
        when(tracker.animate(anyString(), any(AnimationModifier.class))).thenReturn(true);
        when(tracker.animate(anyString(), any(AnimationModifier.class), any(Runnable.class))).thenReturn(true);
        when(tracker.sourceEntity()).thenReturn(sourceEntity);
        when(tracker.bones()).thenReturn(List.of(bone));
    }

    public FakeModel withoutAnimations() {
        when(tracker.animate(anyString(), any(AnimationModifier.class))).thenReturn(false);
        when(tracker.animate(anyString(), any(AnimationModifier.class), any(Runnable.class))).thenReturn(false);
        return this;
    }

    public AnimationModifier animateModifier(String name) {
        ArgumentCaptor<AnimationModifier> captor = ArgumentCaptor.forClass(AnimationModifier.class);
        verify(tracker).animate(org.mockito.ArgumentMatchers.eq(name), captor.capture());
        return captor.getValue();
    }

    public AnimateWithCallback animateWithCallback(String name) {
        ArgumentCaptor<AnimationModifier> modifier = ArgumentCaptor.forClass(AnimationModifier.class);
        ArgumentCaptor<Runnable> callback = ArgumentCaptor.forClass(Runnable.class);
        verify(tracker).animate(org.mockito.ArgumentMatchers.eq(name), modifier.capture(), callback.capture());
        return new AnimateWithCallback(modifier.getValue(), callback.getValue());
    }

    public void verifyGetOrCreate(org.mockito.verification.VerificationMode mode) {
        verify(renderer, mode).getOrCreate(
            any(PlatformEntity.class), any(TrackerModifier.class), org.mockito.ArgumentMatchers.<Consumer<EntityTracker>>any());
    }

    public record AnimateWithCallback(AnimationModifier modifier, Runnable onEnd) {}
}
