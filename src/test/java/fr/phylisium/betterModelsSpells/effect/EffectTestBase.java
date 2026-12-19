package fr.phylisium.betterModelsSpells.effect;

import com.nisovin.magicspells.util.SpellData;
import fr.phylisium.betterModelsSpells.testsupport.Entities;
import fr.phylisium.betterModelsSpells.testsupport.Env;
import fr.phylisium.betterModelsSpells.testsupport.FakeModel;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

abstract class EffectTestBase {
    static final SpellData NO_DATA = SpellData.NULL;

    Env env;
    Entities.FakeWorld world;
    FakeModel model;
    ModelEffect effect;

    @BeforeEach
    void openEnv() {
        env = new Env();
        world = new Entities.FakeWorld();
        model = new FakeModel();
        env.model("foo", model.renderer);
    }

    @AfterEach
    void closeEnv() {
        if (effect != null) effect.turnOff();
        env.close();
    }

    ModelEffect load(String yaml) {
        String full = yaml.contains("model:") ? yaml : "model: foo\n" + yaml;
        YamlConfiguration config = new YamlConfiguration();
        try {
            config.loadFromString(full);
        } catch (InvalidConfigurationException e) {
            throw new IllegalArgumentException(e);
        }
        effect = new ModelEffect();
        effect.loadFromConfiguration(config);
        return effect;
    }
}
