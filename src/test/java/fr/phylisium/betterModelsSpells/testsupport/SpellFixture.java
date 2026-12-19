package fr.phylisium.betterModelsSpells.testsupport;

import com.nisovin.magicspells.Spell;
import com.nisovin.magicspells.util.CastResult;
import com.nisovin.magicspells.util.SpellData;
import com.nisovin.magicspells.util.TargetInfo;
import com.nisovin.magicspells.util.ValidTargetList;
import com.nisovin.magicspells.util.config.ConfigData;
import org.mockito.Mockito;
import org.mockito.invocation.InvocationOnMock;
import org.mockito.stubbing.Answer;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

public final class SpellFixture<T extends Spell> {
    public static final Spell.PostCastAction NO_TARGET = Spell.PostCastAction.ALREADY_HANDLED;

    public final T spell;
    public final List<SpellData> noTargetCalls = new ArrayList<>();
    public final List<SpellData> effectCalls = new ArrayList<>();
    public final ValidTargetList validTargets = Mockito.mock(ValidTargetList.class);

    public Function<SpellData, TargetInfo<org.bukkit.entity.LivingEntity>> targeting = data -> new TargetInfo<>(null, data, false);

    private SpellFixture(T spell) {
        this.spell = spell;
    }

    public static <T extends Spell> SpellFixture<T> of(Class<T> type, String internalName) {
        SpellFixture<?>[] holder = new SpellFixture<?>[1];
        Answer<Object> answer = inv -> holder[0].answer(inv, type);
        T spell = Mockito.mock(type, Mockito.withSettings().defaultAnswer(answer));
        @SuppressWarnings("unchecked")
        SpellFixture<T> fixture = new SpellFixture<>(spell);
        holder[0] = fixture;
        set(spell, "internalName", internalName);
        set(spell, "validTargetList", fixture.validTargets);
        return fixture;
    }

    private Object answer(InvocationOnMock inv, Class<?> type) throws Throwable {
        String name = inv.getMethod().getName();

        if (inv.getMethod().getDeclaringClass().getName().startsWith("fr.phylisium.")) return inv.callRealMethod();
        switch (name) {
            case "noTarget" -> {
                SpellData data = dataArgument(inv);
                noTargetCalls.add(data);
                return new CastResult(NO_TARGET, data);
            }
            case "playSpellEffects" -> {
                if (inv.getArguments().length == 1 && inv.getArgument(0) instanceof SpellData data) effectCalls.add(data);
                return null;
            }
            case "getTargetedEntity" -> {
                return targeting.apply(inv.getArgument(0, SpellData.class));
            }
            default -> {
                return Mockito.RETURNS_DEFAULTS.answer(inv);
            }
        }
    }

    private static SpellData dataArgument(InvocationOnMock inv) {
        Object arg = inv.getArguments()[inv.getArguments().length - 1];
        if (arg instanceof SpellData data) return data;
        if (arg instanceof TargetInfo<?> info) return info.spellData();
        return SpellData.NULL;
    }

    public SpellFixture<T> targetSelf(ConfigData<Boolean> value) {
        set(spell, "targetSelf", value);
        return this;
    }

    public SpellFixture<T> set(String field, Object value) {
        set(spell, field, value);
        return this;
    }

    public static void set(Object target, String name, Object value) {
        for (Class<?> c = target.getClass(); c != null; c = c.getSuperclass()) {
            try {
                Field field = c.getDeclaredField(name);
                field.setAccessible(true);
                field.set(target, value);
                return;
            } catch (NoSuchFieldException ignored) {
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        throw new IllegalArgumentException("no field " + name + " on " + target.getClass());
    }
}
