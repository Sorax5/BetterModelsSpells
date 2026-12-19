package fr.phylisium.betterModelsSpells.util;

import com.nisovin.magicspells.util.SpellData;
import fr.phylisium.betterModelsSpells.testsupport.Env;
import fr.phylisium.betterModelsSpells.testsupport.FakeModel;
import kr.toxicity.model.api.bone.BoneName;
import kr.toxicity.model.api.bone.RenderedBone;
import kr.toxicity.model.api.tracker.TrackerUpdateAction;
import kr.toxicity.model.api.util.function.BonePredicate;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mockito;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

class ModelLookTest {
    private Env env;
    private FakeModel model;

    @BeforeEach
    void setUp() {
        env = new Env();
        model = new FakeModel();
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private void apply(String yaml) throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString(yaml);
        new ModelLook(config).apply(model.tracker, SpellData.NULL);
    }

    @Test
    void emptyConfig_doesNothing() throws Exception {
        apply("{}");
        verifyNoMoreInteractions(model.tracker);
    }

    @Test
    void tint_isForwardedAsRgb() throws Exception {
        apply("tint: \"FF8000\"");
        verify(model.tracker).update(TrackerUpdateAction.tint(0xFF8000));
    }

    @Test
    void glow_false_ignoresGlowColor() throws Exception {
        apply("glow: false\nglow-color: \"00FF00\"");
        verifyNoMoreInteractions(model.tracker);
    }

    @Test
    void glow_true_withoutColor() throws Exception {
        apply("glow: true");
        verify(model.tracker).update(TrackerUpdateAction.glow(true));
        verifyNoMoreInteractions(model.tracker);
    }

    @Test
    void glow_true_withColor_glowsThenColours() throws Exception {
        apply("glow: true\nglow-color: \"00FF00\"");
        InOrder order = Mockito.inOrder(model.tracker);
        order.verify(model.tracker).update(TrackerUpdateAction.glow(true));
        order.verify(model.tracker).update(TrackerUpdateAction.glowColor(0x00FF00));
    }

    @Test
    void glowColorAlone_isIgnored() throws Exception {
        apply("glow-color: \"00FF00\"");
        verifyNoMoreInteractions(model.tracker);
    }

    @Test
    void brightnessMinusOne_isTheDisabledDefault() throws Exception {
        apply("brightness: -1");
        verifyNoMoreInteractions(model.tracker);
    }

    @Test
    void brightnessZero_isAValidLightLevel() throws Exception {
        apply("brightness: 0");
        verify(model.tracker).update(TrackerUpdateAction.brightness(0, 0));
    }

    @Test
    void brightness_usesTheSameValueForBlockAndSkyLight() throws Exception {
        apply("brightness: 12");
        verify(model.tracker).update(TrackerUpdateAction.brightness(12, 12));
    }

    @Test
    void enchant_true_addsGlint() throws Exception {
        apply("enchant: true");
        verify(model.tracker).update(TrackerUpdateAction.enchant(true));
    }

    @Test
    void enchant_false_isIgnored() throws Exception {
        apply("enchant: false");
        verifyNoMoreInteractions(model.tracker);
    }

    @Test
    void hideBones_hidesEachBoneWithItsChildren_inListOrder() throws Exception {
        apply("hide-bones:\n  - arm\n  - head");

        ArgumentCaptor<BonePredicate> predicates = ArgumentCaptor.forClass(BonePredicate.class);
        verify(model.tracker, Mockito.times(2)).update(eq(TrackerUpdateAction.togglePart(false)), predicates.capture());

        List<BonePredicate> captured = predicates.getAllValues();
        assertTrue(matches(captured.get(0), "arm"));
        assertFalse(matches(captured.get(0), "head"));
        assertTrue(matches(captured.get(1), "head"));
        assertFalse(matches(captured.get(1), "arm"));
    }

    @Test
    void hideBones_appliesToChildren() throws Exception {
        apply("hide-bones: [arm]");

        ArgumentCaptor<BonePredicate> predicate = ArgumentCaptor.forClass(BonePredicate.class);
        verify(model.tracker).update(eq(TrackerUpdateAction.togglePart(false)), predicate.capture());
        assertEquals(BonePredicate.name("arm").withChildren().applyAtChildren(), predicate.getValue().applyAtChildren());
    }

    @Test
    void everyOption_isAppliedInDocumentedOrder() throws Exception {
        apply("tint: \"010203\"\nglow: true\nglow-color: \"0A0B0C\"\nbrightness: 5\nenchant: true\nhide-bones: [wing]");

        InOrder order = Mockito.inOrder(model.tracker);
        order.verify(model.tracker).update(TrackerUpdateAction.tint(0x010203));
        order.verify(model.tracker).update(TrackerUpdateAction.glow(true));
        order.verify(model.tracker).update(TrackerUpdateAction.glowColor(0x0A0B0C));
        order.verify(model.tracker).update(TrackerUpdateAction.brightness(5, 5));
        order.verify(model.tracker).update(TrackerUpdateAction.enchant(true));
        order.verify(model.tracker).update(eq(TrackerUpdateAction.togglePart(false)), any(BonePredicate.class));
        verify(model.tracker, never()).animate(any(String.class));
    }

    private boolean matches(BonePredicate predicate, String boneName) {
        RenderedBone bone = Mockito.mock(RenderedBone.class);
        when(bone.name()).thenReturn(BoneName.of(boneName));
        return predicate.test(bone);
    }
}
