package fr.phylisium.betterModelsSpells.passive;

import com.nisovin.magicspells.spells.PassiveSpell;
import fr.phylisium.betterModelsSpells.testsupport.Entities;
import fr.phylisium.betterModelsSpells.testsupport.Env;
import kr.toxicity.model.api.bone.BoneName;
import kr.toxicity.model.api.bone.RenderedBone;
import kr.toxicity.model.api.event.ModelDamageSource;
import kr.toxicity.model.api.event.ModelEventListener;
import kr.toxicity.model.api.event.hitbox.HitBoxDamagedEvent;
import kr.toxicity.model.api.event.hitbox.HitBoxInteractAtEvent;
import kr.toxicity.model.api.nms.HitBox;
import kr.toxicity.model.api.platform.PlatformEntity;
import kr.toxicity.model.api.platform.PlatformPlayer;
import kr.toxicity.model.api.tracker.EntityTracker;
import kr.toxicity.model.api.tracker.EntityTrackerRegistry;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ModelHitBoxListenerTest {
    private Env env;
    private Entities.FakeWorld world;
    private PassiveSpell passive;

    private HitBox hitBox;
    private PlatformEntity casterPlatform;
    private PlatformEntity sourcePlatform;
    private LivingEntity caster;
    private LivingEntity carrier;
    private EntityTracker tracker;
    private RenderedBone positionBone;
    private HitBoxDamagedEvent hitEvent;
    private boolean eventCancelled;

    @BeforeEach
    void setUp() {
        env = new Env();
        world = new Entities.FakeWorld();
        passive = mock(PassiveSpell.class);

        caster = Entities.living(world, 0, 0, 0);
        carrier = Entities.living(world, 5, 5, 5);
        casterPlatform = platformFor(caster);
        sourcePlatform = platformFor(carrier);

        positionBone = mock(RenderedBone.class);
        tracker = mock(EntityTracker.class);
        when(tracker.name()).thenReturn("Dragon");
        when(tracker.bone(org.mockito.ArgumentMatchers.<Predicate<RenderedBone>>any())).thenAnswer(inv ->
            inv.<Predicate<RenderedBone>>getArgument(0).test(positionBone) ? positionBone : null);
        EntityTrackerRegistry registry = mock(EntityTrackerRegistry.class);
        when(registry.trackers()).thenReturn(List.of(tracker));

        hitBox = mock(HitBox.class);
        when(hitBox.source()).thenReturn(sourcePlatform);
        when(hitBox.registry()).thenReturn(Optional.of(registry));
        when(hitBox.positionSource()).thenReturn(positionBone);
        when(hitBox.groupName()).thenReturn(BoneName.of("b_core"));

        ModelDamageSource source = mock(ModelDamageSource.class);
        when(source.getCausingEntity()).thenReturn(casterPlatform);
        hitEvent = mock(HitBoxDamagedEvent.class);
        when(hitEvent.getHitBox()).thenReturn(hitBox);
        when(hitEvent.getSource()).thenReturn(source);
        eventCancelled = false;
        when(hitEvent.isCancelled()).thenAnswer(inv -> eventCancelled);
    }

    @AfterEach
    void tearDown() {
        env.close();
    }

    private PlatformEntity platformFor(LivingEntity entity) {
        PlatformEntity platform = mock(PlatformEntity.class);
        UUID uuid = entity.getUniqueId();
        when(platform.uuid()).thenReturn(uuid);
        env.worldEntity(uuid, entity);
        return platform;
    }

    private ModelHitBoxListener.Hit hit(String filter) {
        ModelHitBoxListener.Hit listener = spy(new ModelHitBoxListener.Hit());
        listener.setPassiveSpell(passive);
        doReturn(true).when(listener).canTrigger(any(LivingEntity.class));
        doReturn(true).when(listener).isCancelStateOk(anyBoolean());
        doAnswer(inv -> false).when(listener).cancelDefaultAction(anyBoolean());
        listener.initialize(filter);
        return listener;
    }

    private void fire(HitBoxDamagedEvent event) {
        env.subscriptions.get(0).fire(event);
    }

    private void assertNotActivated() {
        verify(passive, never()).activate(any(LivingEntity.class), any(LivingEntity.class));
        verify(passive, never()).activate(any(LivingEntity.class), any(Location.class));
    }

    @Nested
    class Subscription {
        @Test
        void hit_subscribesToHitBoxDamagedEvent_whilePluginEnabled() {
            hit("");

            assertEquals(1, env.subscriptions.size());
            assertEquals(HitBoxDamagedEvent.class, env.subscriptions.get(0).eventClass());
            assertTrue(env.subscriptions.get(0).application().isEnabled());
            when(env.plugin.isEnabled()).thenReturn(false);
            assertEquals(false, env.subscriptions.get(0).application().isEnabled());
        }

        @Test
        void interact_subscribesToHitBoxInteractAtEvent() {
            new ModelHitBoxListener.Interact().initialize("");

            assertEquals(HitBoxInteractAtEvent.class, env.subscriptions.get(0).eventClass());
        }

        @Test
        void turnOff_unregistersTheSubscription() {
            ModelHitBoxListener.Hit listener = hit("");

            listener.turnOff();

            verify(env.subscriptions.get(0).listener()).unregister();
        }

        @Test
        void turnOff_beforeInitialize_isHarmless() {
            new ModelHitBoxListener.Hit().turnOff();
            ModelEventListener.NONE.unregister();
        }

        @Test
        void passiveNames() {
            assertEquals("modelhit", ModelHitBoxListener.Hit.class.getAnnotation(com.nisovin.magicspells.util.Name.class).value());
            assertEquals("modelinteract", ModelHitBoxListener.Interact.class.getAnnotation(com.nisovin.magicspells.util.Name.class).value());
        }
    }

    @Nested
    class Filters {
        @Test
        void empty_matchesEveryHitBox_evenWithoutARegistry() {
            when(hitBox.registry()).thenReturn(Optional.empty());
            hit("");

            fire(hitEvent);

            verify(passive).activate(caster, carrier);
        }

        @Test
        void modelName_matches_caseInsensitively() {
            hit("DRAGON");
            fire(hitEvent);
            verify(passive).activate(caster, carrier);
        }

        @Test
        void otherModel_doesNotMatch() {
            hit("wolf");
            fire(hitEvent);
            assertNotActivated();
        }

        @Test
        void modelAndBoneWithoutPrefix_matches() {
            hit("dragon:core");
            fire(hitEvent);
            verify(passive).activate(caster, carrier);
        }

        @Test
        void modelAndRawBoneName_matches() {
            hit("dragon:b_core");
            fire(hitEvent);
            verify(passive).activate(caster, carrier);
        }

        @Test
        void boneWithUppercaseLetters_matchesTheLowerCaseFilter() {
            when(hitBox.groupName()).thenReturn(BoneName.of("b_CoRe"));
            hit("dragon:core");
            fire(hitEvent);
            verify(passive).activate(caster, carrier);
        }

        @Test
        void boneWithUppercaseLetters_matchesTheLowerCaseRawFilter() {
            when(hitBox.groupName()).thenReturn(BoneName.of("b_CoRe"));
            hit("DRAGON:B_CORE");
            fire(hitEvent);
            verify(passive).activate(caster, carrier);
        }

        @Test
        void otherBone_doesNotMatch() {
            hit("dragon:wing");
            fire(hitEvent);
            assertNotActivated();
        }

        @Test
        void list_matchesAnyEntry_spacesAndEmptiesIgnored() {
            hit(" wolf , Dragon : Core ,, ");
            fire(hitEvent);
            verify(passive).activate(caster, carrier);
        }

        @Test
        void list_withoutAMatch_doesNotTrigger() {
            hit("wolf, fox:tail");
            fire(hitEvent);
            assertNotActivated();
        }

        @Test
        void onlySeparators_isTheSameAsNoFilter() {
            hit(" , ,, ");
            fire(hitEvent);
            verify(passive).activate(caster, carrier);
        }

        @Test
        void withFilter_andNoRegistry_theModelNameIsEmpty() {
            when(hitBox.registry()).thenReturn(Optional.empty());
            hit("dragon");
            fire(hitEvent);
            assertNotActivated();
        }

        @Test
        void withFilter_andTrackerNotOwningTheBone_theModelNameIsEmpty() {
            doReturn(null).when(tracker).bone(org.mockito.ArgumentMatchers.<Predicate<RenderedBone>>any());
            hit("dragon");
            fire(hitEvent);
            assertNotActivated();
        }

        @Test
        void bareBoneFilterMatchesWhenTheModelNameIsUnknown_currentBehaviour() {
            when(hitBox.registry()).thenReturn(Optional.empty());
            hit(":core");
            fire(hitEvent);
            verify(passive).activate(caster, carrier);
        }
    }

    @Nested
    class Handling {
        @Test
        void livingTarget_activatesWithCasterAndTarget() {
            hit("");
            fire(hitEvent);
            verify(passive).activate(caster, carrier);
            verify(passive, never()).activate(any(LivingEntity.class), any(Location.class));
        }

        @Test
        void nonLivingTarget_activatesAtItsLocation() {
            Entity armorStandLike = Entities.plain(world, 7, 8, 9);
            UUID standId = armorStandLike.getUniqueId();
            when(sourcePlatform.uuid()).thenReturn(standId);
            env.worldEntity(armorStandLike.getUniqueId(), armorStandLike);
            hit("");

            fire(hitEvent);

            org.mockito.ArgumentCaptor<Location> at = org.mockito.ArgumentCaptor.forClass(Location.class);
            verify(passive).activate(org.mockito.ArgumentMatchers.eq(caster), at.capture());
            assertEquals(8, at.getValue().getY());
            verify(passive, never()).activate(any(LivingEntity.class), any(LivingEntity.class));
        }

        @Test
        void noCausingEntity_doesNothing() {
            hit("");
            when(hitEvent.getSource().getCausingEntity()).thenReturn(null);
            fire(hitEvent);
            assertNotActivated();
        }

        @Test
        void cancelStateNotOk_doesNothing() {
            ModelHitBoxListener.Hit listener = hit("");
            eventCancelled = true;
            doReturn(false).when(listener).isCancelStateOk(true);

            fire(hitEvent);

            verify(listener).isCancelStateOk(true);
            assertNotActivated();
        }

        @Test
        void casterNotInTheWorld_doesNothing() {
            hit("");
            env.worldEntities.remove(caster.getUniqueId());
            fire(hitEvent);
            assertNotActivated();
        }

        @Test
        void nonLivingCaster_doesNothing() {
            hit("");
            Entity projectile = Entities.plain(world, 0, 0, 0);
            UUID projectileId = projectile.getUniqueId();
            when(casterPlatform.uuid()).thenReturn(projectileId);
            env.worldEntity(projectile.getUniqueId(), projectile);
            fire(hitEvent);
            assertNotActivated();
        }

        @Test
        void canTriggerFalse_doesNothing() {
            ModelHitBoxListener.Hit listener = hit("");
            doReturn(false).when(listener).canTrigger(any(LivingEntity.class));
            fire(hitEvent);
            verify(listener).canTrigger(caster);
            assertNotActivated();
        }

        @Test
        void targetNotInTheWorld_doesNothing() {
            hit("");
            env.worldEntities.remove(carrier.getUniqueId());
            fire(hitEvent);
            assertNotActivated();
        }

        @Test
        void hittingYourOwnModel_doesNothing() {
            hit("");
            UUID casterId = caster.getUniqueId();
            when(sourcePlatform.uuid()).thenReturn(casterId);
            fire(hitEvent);
            assertNotActivated();
        }

        @Test
        void cancelDefaultAction_true_cancelsTheEvent() {
            ModelHitBoxListener.Hit listener = hit("");
            when(passive.activate(caster, carrier)).thenReturn(true);
            doAnswer(inv -> inv.getArgument(0)).when(listener).cancelDefaultAction(anyBoolean());

            fire(hitEvent);

            verify(listener).cancelDefaultAction(true);
            verify(hitEvent).setCancelled(true);
        }

        @Test
        void cancelDefaultAction_false_leavesTheEventAlone() {
            ModelHitBoxListener.Hit listener = hit("");
            when(passive.activate(caster, carrier)).thenReturn(true);

            fire(hitEvent);

            verify(listener).cancelDefaultAction(true);
            verify(hitEvent, never()).setCancelled(anyBoolean());
        }

        @Test
        void theActivationResultIsWhatCancelDefaultActionSees() {
            ModelHitBoxListener.Hit listener = hit("");
            when(passive.activate(caster, carrier)).thenReturn(false);

            fire(hitEvent);

            verify(listener).cancelDefaultAction(false);
        }
    }

    @Nested
    class InteractVariant {
        @Test
        void theCasterIsTheInteractingPlayer() {
            ModelHitBoxListener.Interact listener = spy(new ModelHitBoxListener.Interact());
            listener.setPassiveSpell(passive);
            doReturn(true).when(listener).canTrigger(any(LivingEntity.class));
            doReturn(true).when(listener).isCancelStateOk(anyBoolean());
            listener.initialize("dragon:core");

            PlatformPlayer who = mock(PlatformPlayer.class);
            UUID whoId = caster.getUniqueId();
            when(who.uuid()).thenReturn(whoId);
            HitBoxInteractAtEvent event = mock(HitBoxInteractAtEvent.class);
            when(event.getHitBox()).thenReturn(hitBox);
            when(event.getWho()).thenReturn(who);
            when(event.isCancelled()).thenReturn(false);

            env.subscriptions.get(0).fire(event);

            verify(passive).activate(caster, carrier);
            assertSame(HitBoxInteractAtEvent.class, env.subscriptions.get(0).eventClass());
        }

        @Test
        void unknownPlayerPlatformObject_doesNothing() {
            ModelHitBoxListener.Interact listener = spy(new ModelHitBoxListener.Interact());
            listener.setPassiveSpell(passive);
            listener.initialize("");
            HitBoxInteractAtEvent event = mock(HitBoxInteractAtEvent.class);
            when(event.getHitBox()).thenReturn(hitBox);
            when(event.getWho()).thenReturn(null);

            env.subscriptions.get(0).fire(event);

            assertNotActivated();
        }
    }
}
