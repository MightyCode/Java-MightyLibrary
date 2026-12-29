package io.github.mightycode.mightylibmanual;

import io.github.mightycode.mightylib.main.EngineConfig;
import io.github.mightycode.mightylib.registry.EngineRegistry;
import io.github.mightycode.mightylib.registry.IPlugin;
import io.github.mightycode.mightylib.registry.Identifier;
import io.github.mightycode.mightylib.saves.GameSave;
import io.github.mightycode.mightylib.saves.GameSaves;
import io.github.mightycode.mightylib.saves.SaveResult;
import io.github.mightycode.mightylib.saves.SaveUpgrade;
import io.github.mightycode.mightylib.saves.SavedObject;
import org.json.JSONObject;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * The example of the page about the saves: a shop that keeps its coins and its shelf. The shelf is a Java object, whose
 * first version kept the names shown to the player, and that keeps the potions of a mod taken out.
 */
public final class PotionShop {
    static final String SHOP = "potionshop";

    private PotionShop() {}

    /** The settings of the game. */
    public static EngineConfig config() {
        return new EngineConfig().addPlugin(new ShopPlugin());
    }

    // @start region=object
    // What is on the shelf: how many of each potion, by identifier
    static final class Shelf {
        static final SavedObject<Shelf> SAVED =
                SavedObject.of("potionshop:shelf", Shelf::new, Shelf::fromJson, Shelf::toJson);

        private final Map<Identifier, Integer> potions = new TreeMap<>();

        void add(Identifier potion, int count) {
            potions.merge(potion, count, Integer::sum);
        }

        int count(Identifier potion) {
            return potions.getOrDefault(potion, 0);
        }

        // An exception refuses the save, and its file stays as it is: better than a shelf half read
        private static Shelf fromJson(JSONObject json) {
            Shelf shelf = new Shelf();
            for (String name : json.keySet())
                shelf.add(Identifier.parse(name), json.getInt(name));
            return shelf;
        }

        private JSONObject toJson() {
            JSONObject json = new JSONObject();
            potions.forEach((potion, count) -> json.put(potion.toString(), count));
            return json;
        }

        // @start region=unknown
        // What the player can sell. The potions of a mod taken out stay on the shelf: written again, not offered
        int countForSale(Set<Identifier> known) {
            int count = 0;
            for (Map.Entry<Identifier, Integer> entry : potions.entrySet())
                count += known.contains(entry.getKey()) ? entry.getValue() : 0;
            return count;
        }
        // @end
    }
    // @end

    // @start region=plugin
    private static final class ShopPlugin implements IPlugin {
        @Override
        public String namespace() {
            return SHOP;
        }

        @Override
        public void register(EngineRegistry registry) {
            registry.saves().object(Shelf.SAVED)
                    .version(2).upgrade(1, PotionShop::fromVersion1);
        }
    }
    // @end

    // @start region=upgrade
    // The names of the version 1, as they were: never those of the classes of today, which will change again
    private static final Map<String, String> POTIONS_OF_VERSION_1 =
            Map.of("Healing potion", "potionshop:healing", "Night potion", "potionshop:night");

    // The version 1 kept the names shown to the player: {"Healing potion": 3}
    private static void fromVersion1(SaveUpgrade save) {
        save.object("shelf").ifPresent(old -> {
            JSONObject shelf = new JSONObject();
            for (String name : old.keySet()) {
                String potion = POTIONS_OF_VERSION_1.get(name);
                if (potion == null)
                    throw new IllegalArgumentException("No potion " + name + " in the version 1");
                shelf.put(potion, old.getInt(name));
            }
            save.setObject("shelf", shelf);
        });
    }
    // @end

    // @start region=play
    /** Plays the save of a slot. False when it can't be read: its file is kept, and the player told why. */
    public static boolean open(GameSaves saves, String slot) throws IOException {
        SaveResult result = saves.load(slot);
        switch (result.state()) {
            case VALID:
            case BACKUP:
                return true;
            case ABSENT:
                saves.create(slot);
                return true;
            default:
                return false;
        }
    }

    /** A potion brewed: the values and the objects of the save are changed as they are, nothing else is to be said. */
    public static void brew(GameSave save, Identifier potion) {
        save.get(Shelf.SAVED).add(potion, 1);
        save.section(SHOP).values().setInt("brewed", save.section(SHOP).values().getInt("brewed", 0) + 1);
    }
    // @end
}
