package fr.phylisium.betterModelsSpells.util;

import com.nisovin.magicspells.util.config.ConfigDataUtil;
import fr.phylisium.betterModelsSpells.effect.ModelEffect;
import fr.phylisium.betterModelsSpells.testsupport.Env;
import fr.phylisium.betterModelsSpells.testsupport.FakeModel;
import kr.toxicity.model.api.bone.BoneName;
import kr.toxicity.model.api.data.blueprint.BlueprintAnimation;
import kr.toxicity.model.api.data.renderer.RendererGroup;
import kr.toxicity.model.api.event.PluginEndReloadEvent;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LoadChecksTest {
    private Env env;
    private FakeModel golem;

    @BeforeEach
    void setUp() {
        env = new Env();
        golem = new FakeModel();
        Map<String, BlueprintAnimation> animations = new HashMap<>();
        animations.put("idle", mock(BlueprintAnimation.class));
        animations.put("attack", mock(BlueprintAnimation.class));
        when(golem.renderer.animations()).thenReturn(animations);
        RendererGroup core = mock(RendererGroup.class);
        BoneName coreName = BoneName.of("b_core");
        when(core.name()).thenReturn(coreName);
        when(golem.renderer.flatten()).thenAnswer(inv -> Stream.of(core));
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private void runTick() {
        List<Runnable> ticks = List.copyOf(env.loadCheckTicks);
        env.loadCheckTicks.clear();
        ticks.forEach(Runnable::run);
    }

    @Test
    void nothingToCheck_queuesNothing() {
        LoadChecks.check("owner", null, "idle", "core", false);
        LoadChecks.check("owner", null, null, null, false);
        assertTrue(env.loadCheckTicks.isEmpty());
    }

    @Test
    void checksAreDeferredToANextTick_andScheduledOnce() {
        env.model("golem", golem.renderer);
        LoadChecks.check("a", "golem", "nope", null, false);
        LoadChecks.check("b", "golem", "nope", null, false);

        assertEquals(1, env.loadCheckTicks.size());
        assertTrue(env.warnings.isEmpty());

        runTick();
        assertEquals(List.of("a: model 'golem' has no animation 'nope'.", "b: model 'golem' has no animation 'nope'."), env.warnings);
    }

    @Test
    void unknownModel() {
        env.model("golem", golem.renderer);
        LoadChecks.check("Spell 'x'", "ghost", "idle", "core", false);
        runTick();

        assertEquals(List.of("Spell 'x': unknown model 'ghost'."), env.warnings);
    }

    @Test
    void unknownAnimation_andUnknownBone() {
        env.model("golem", golem.renderer);
        LoadChecks.check("o", "golem", "roar", "wing", false);
        runTick();

        assertEquals(List.of("o: model 'golem' has no animation 'roar'.", "o: model 'golem' has no bone 'wing'."), env.warnings);
    }

    @Test
    void knownNames_doNotWarn_boneWithOrWithoutPrefix_anyCase() {
        env.model("golem", golem.renderer);
        LoadChecks.check("o", "golem", "idle", "core", false);
        LoadChecks.check("o", "golem", "attack", "B_CORE", false);
        runTick();

        assertTrue(env.warnings.isEmpty());
    }

    @Test
    void limbModels_areLookedUpAmongThePlayerModels() {
        env.limb("steve", golem.renderer);
        LoadChecks.check("playeranimation effect", "steve", "idle", null, true);
        LoadChecks.check("playeranimation effect", "steve", "idle", null, false);
        runTick();

        assertEquals(List.of("playeranimation effect: unknown model 'steve'."), env.warnings);
    }

    @Test
    void animationOrBoneWithoutAModel_isNotChecked() {
        env.model("golem", golem.renderer);
        LoadChecks.check("o", null, "nope", "nope", false);
        assertTrue(env.loadCheckTicks.isEmpty());
        runTick();
        assertTrue(env.warnings.isEmpty());
    }

    @Test
    void whenBetterModelHasNoModelYet_checksWaitForItsReloadEvent() {
        LoadChecks.check("o", "golem", "idle", null, false);
        runTick();

        assertTrue(env.warnings.isEmpty(), "BetterModel has not imported its models yet");
        assertEquals(1, env.subscriptions.size());
        assertEquals(PluginEndReloadEvent.class, env.subscriptions.get(0).eventClass());

        env.model("golem", golem.renderer);
        env.subscriptions.get(0).fire(mock(PluginEndReloadEvent.class));
        assertTrue(env.warnings.isEmpty(), "golem exists and has idle");

        LoadChecks.check("o", "ghost", null, null, false);
        runTick();
        assertEquals(List.of("o: unknown model 'ghost'."), env.warnings);
        assertEquals(1, env.subscriptions.size(), "one subscription, not one per flush");
    }

    @Test
    void whileWaiting_laterChecksStillQueueUp() {
        LoadChecks.check("a", "ghost", null, null, false);
        runTick();
        LoadChecks.check("b", "ghost", null, null, false);
        runTick();
        assertEquals(1, env.subscriptions.size());

        env.subscriptions.get(0).fire(mock(PluginEndReloadEvent.class));
        assertEquals(List.of("a: unknown model 'ghost'.", "b: unknown model 'ghost'."), env.warnings);
    }

    @Test
    void constant_isNullForUnsetKeys() throws Exception {
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString("model: golem");
        assertEquals("golem", LoadChecks.constant(ConfigDataUtil.getString(config, "model", null)));
        assertNull(LoadChecks.constant(ConfigDataUtil.getString(config, "animation", null)));
        assertNull(LoadChecks.constant(null));
    }

    @Test
    void bettermodelEffect_warnsForItsConstantNames() throws Exception {
        env.model("golem", golem.renderer);
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString("model: golem\nanimation: roar\nduration: 20\nbone-model: golem\nbone: wing");
        new ModelEffect().loadFromConfiguration(config);
        runTick();

        assertEquals(List.of("bettermodel effect: model 'golem' has no animation 'roar'.", "bettermodel effect: model 'golem' has no bone 'wing'."), env.warnings);
    }

    @Test
    void bettermodelEffect_withKnownNames_isQuiet() throws Exception {
        env.model("golem", golem.renderer);
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString("model: golem\nanimation: idle\nduration: 20\nbone-model: golem\nbone: core");
        new ModelEffect().loadFromConfiguration(config);
        runTick();

        assertTrue(env.warnings.isEmpty());
    }

    @Test
    void modelDisguise_usesTheOwnerText() throws Exception {
        env.model("golem", golem.renderer);
        YamlConfiguration config = new YamlConfiguration();
        config.loadFromString("model: ghost");
        new ModelDisguise(config).checkAtLoad("ModelSpell 'spike'");
        runTick();

        assertEquals(List.of("ModelSpell 'spike': unknown model 'ghost'."), env.warnings);
    }
}
