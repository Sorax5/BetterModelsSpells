package fr.phylisium.betterModelsSpells.condition;

import com.nisovin.magicspells.util.Name;
import kr.toxicity.model.api.animation.RunningAnimation;
import kr.toxicity.model.api.tracker.EntityTracker;

@Name("modelanimation")
public class ModelAnimationCondition extends ModelPairCondition {
    @Override
    String conditionName() {
        return "modelanimation";
    }

    @Override
    boolean matches(EntityTracker tracker, String animation) {
        return tracker.bones().stream().anyMatch(bone -> {
            RunningAnimation running = bone.runningAnimation();
            return running != null && running.name().equalsIgnoreCase(animation);
        });
    }

    @Override
    void queueLoadCheck(String owner) {
        check(owner, model, name, null);
    }
}
