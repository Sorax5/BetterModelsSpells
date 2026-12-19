package fr.phylisium.betterModelsSpells.condition;

import com.nisovin.magicspells.util.Name;
import fr.phylisium.betterModelsSpells.util.ModelNames;
import kr.toxicity.model.api.tracker.EntityTracker;

@Name("hasbone")
public class HasBoneCondition extends ModelPairCondition {
    @Override
    String conditionName() {
        return "hasbone";
    }

    @Override
    boolean matches(EntityTracker tracker, String bone) {
        return ModelNames.bone(tracker, bone) != null;
    }

    @Override
    void queueLoadCheck(String owner) {
        check(owner, model, null, name);
    }
}
