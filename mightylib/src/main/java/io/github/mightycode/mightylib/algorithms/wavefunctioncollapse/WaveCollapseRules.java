package io.github.mightycode.mightylib.algorithms.wavefunctioncollapse;

import io.github.mightycode.mightylib.resources.DataType;
import io.github.mightycode.mightylib.resources.data.JSONFile;
import io.github.mightycode.mightylib.utils.Logger;
import org.joml.Vector2i;
import org.json.JSONArray;
import org.json.JSONObject;

import java.util.*;

public final class WaveCollapseRules extends DataType {
    // The keys of the root that are not tile rules
    private static final Set<String> RESERVED_KEYS = Set.of("info", "initial");

    private JSONFile data;

    public static final class Rule {
        private static final Vector2i INITIAL_POS = new Vector2i(0, 0);

        // The key of the initial rule (a new vector each time: the shared one can't be changed)
        public static Vector2i initialPosition() {
            return new Vector2i(INITIAL_POS);
        }
        private final int id;
        private final List<Vector2i> directions;
        
        // available tile as bits
        private final List<Set<Integer>> availableTiles;

        public Rule(int elementId){
            this.id = elementId;
            this.availableTiles = new ArrayList<>();
            this.directions = new ArrayList<>();
        }

        public void addDirection(Vector2i direction){
            if (getDirectionIndex(direction) != -1)
                return;

            directions.add(direction);
            availableTiles.add(new HashSet<>());
        }

        private int getDirectionIndex(Vector2i pos){
            for (int i = 0; i < directions.size(); ++i){
                Vector2i direction = directions.get(i);

                if (direction.x == pos.x && direction.y == pos.y)
                    return i;
            }

            return -1;
        }

        public void addAvailableId(Vector2i pos, int tileId) {
            availableTiles.get(getDirectionIndex(pos)).add(tileId);
        }


        public void addAvailableIds(Vector2i pos, Collection<Integer> tilesId){
            availableTiles.get(getDirectionIndex(pos)).addAll(tilesId);
        }

        public Set<Integer> getAvailableIds(Vector2i pos){
            return availableTiles.get(getDirectionIndex(pos));
        }

        public int getElementId() {
            return id;
        }

        public List<Vector2i> getDirections() {
            return directions;
        }

        // One line per direction: its available tiles
        public String describe() {
            StringBuilder text = new StringBuilder();
            for (int i = 0; i < directions.size(); ++i){
                Vector2i direction = directions.get(i);
                text.append("\tDirection ").append(direction.x).append(", ").append(direction.y).append(" : ");
                for (Integer id : availableTiles.get(i))
                    text.append("  ").append(id);
                text.append('\n');
            }
            return text.toString();
        }
    }

    public WaveCollapseRules(String dataName) {
        super(TYPE_SET_UP.THREAD_CONTEXT, dataName);
    }

    private String recommendedTileset;
    private int numberRuledTiles;

    private Map<Integer, Rule> rules;

    private Rule initialRule;

    public void setData(JSONFile jsonFile) {
        if (isLoaded())
            throw new RuntimeException("Data already loaded");

        data = jsonFile;
        addDependency(data);
    }

    @Override
    protected DataType createReloadCopy() {
        return new WaveCollapseRules(getDataName());
    }

    @Override
    protected void swapContent(DataType copy) {
        WaveCollapseRules other = (WaveCollapseRules) copy;

        JSONFile otherData = other.data;
        other.data = data;
        data = otherData;

        String otherTileset = other.recommendedTileset;
        other.recommendedTileset = recommendedTileset;
        recommendedTileset = otherTileset;

        int otherNumber = other.numberRuledTiles;
        other.numberRuledTiles = numberRuledTiles;
        numberRuledTiles = otherNumber;

        Map<Integer, Rule> otherRules = other.rules;
        other.rules = rules;
        rules = otherRules;

        Rule otherInitial = other.initialRule;
        other.initialRule = initialRule;
        initialRule = otherInitial;
    }

    @Override
    protected boolean internLoad() {
        JSONObject root = data.getObject();
        JSONObject info = root.getJSONObject("info");

        recommendedTileset = info.getString("tileset");
        numberRuledTiles = 0;

        rules = new TreeMap<>(Comparator.comparingInt(o -> o));
        initialRule = new Rule(-1);

        // The key of each rule ("012" and "12" are the same tile: only the first one in key order is kept, the
        // order of a JSON object is not stable)
        Map<Integer, String> ruleKeys = new HashMap<>();
        for (String key : new TreeSet<>(root.keySet())){
            if (RESERVED_KEYS.contains(key))
                continue;

            Integer id = TileId(key);
            if (id == null) {
                Logger.Warn(Logger.CATEGORY_RESOURCES, "Wave collapse rules " + getDataName() + ": the key \"" + key
                        + "\" is not a tile id, ignored");
                continue;
            }

            if (ruleKeys.containsKey(id)) {
                Logger.Warn(Logger.CATEGORY_RESOURCES, "Wave collapse rules " + getDataName() + ": the key \"" + key
                        + "\" is the tile " + id + " again (key \"" + ruleKeys.get(id) + "\"), ignored");
                continue;
            }

            ruleKeys.put(id, key);
            rules.put(id, new Rule(id));
            ++numberRuledTiles;
        }

        initialRule.addDirection(Rule.initialPosition());
        initialRule.addAvailableIds(Rule.initialPosition(), makeAvailableList(root.getJSONObject("initial")));

        if (info.getString("type").equals("list"))
            parseListIdTypeFile(ruleKeys);
        else if (info.getString("type").equals("connections"))
            parseGridTypeFile(ruleKeys);
        else
            throw new RuntimeException("Unknown type " + info.getString("type"));

        return true;
    }

    private void parseListIdTypeFile(Map<Integer, String> ruleKeys){
        JSONObject root = data.getObject();

        // Add all rules
        for (Map.Entry<Integer, String> ruleKey : ruleKeys.entrySet()){
            int id = ruleKey.getKey();

            // Add all directions
            JSONArray dependencyList = root.getJSONObject(ruleKey.getValue()).getJSONArray("list");

            for (int i = 0; i < dependencyList.length(); ++i){
                JSONObject dependency = dependencyList.getJSONObject(i);
                List<Vector2i> directions = new ArrayList<>();

                if (dependency.keySet().contains("directions")){
                    JSONArray directionsArray = dependency.getJSONArray("directions");

                    for (int j = 0; j < directionsArray.length(); ++j){
                        JSONArray directionObject = directionsArray.getJSONArray(j);

                        directions.add(new Vector2i(directionObject.getInt(0), directionObject.getInt(1)));
                    }
                } else if (dependency.keySet().contains("direction")){
                    JSONArray directionObject = dependency.getJSONArray("direction");

                    directions.add(new Vector2i(directionObject.getInt(0), directionObject.getInt(1)));
                }

                Set<Integer> available = makeAvailableList(dependency.getJSONObject("available"));

                for (Vector2i directionsPos : directions){
                    Rule rule = rules.get(id);
                    rule.addDirection(directionsPos);
                    rule.addAvailableIds(directionsPos, available);
                }
            }
        }
    }

    // The tile id written in a key, null when the key is not a number
    static Integer TileId(String key) {
        try {
            return Integer.parseInt(key);
        } catch (NumberFormatException e) {
            return null;
        }
    }


    private void parseGridTypeFile(Map<Integer, String> ruleKeys) {
        JSONObject root = data.getObject();
        Map<Vector2i, Map<Integer, Set<Integer>>> typedRules = new HashMap<>();

        for (Map.Entry<Integer, Rule> entry : rules.entrySet()) {
            Integer id = entry.getKey();
            Rule rule = entry.getValue();
            JSONObject jsonRule = root.getJSONObject(ruleKeys.get(id));
            JSONArray connections = jsonRule.getJSONArray("connections");

            for (int i = 0; i < connections.length(); ++i) {
                JSONObject connection = connections.getJSONObject(i);

                JSONArray directions = connection.getJSONArray("directions");
                JSONArray types = connection.getJSONArray("types");

                // Add self to all direction
                for (int j = 0; j < directions.length(); ++j) {
                    Vector2i direction = new Vector2i(directions.getJSONArray(j).getInt(0),
                            directions.getJSONArray(j).getInt(1));
                    rule.addDirection(direction);

                    Map<Integer, Set<Integer>> selfGroup = getValue(typedRules, direction);
                    if (selfGroup == null) {
                        selfGroup = new HashMap<>();
                    }

                    typedRules.put(direction, selfGroup);

                    for (int k = 0; k < types.length(); ++k) {
                        int groupType = types.getInt(k);

                        if (!selfGroup.containsKey(groupType))
                            selfGroup.put(groupType, new HashSet<>());

                        selfGroup.get(groupType).add(id);
                    }
                }

                // Check for all group, for all direction and add ids to each other rules.
                for (int j = 0; j < directions.length(); ++j) {
                    Vector2i direction = new Vector2i(directions.getJSONArray(j).getInt(0),
                            directions.getJSONArray(j).getInt(1));

                    Vector2i oppositeDirection = direction.mul(-1, new Vector2i());
                    Map<Integer, Set<Integer>> connectionGroupMap = getValue(typedRules, oppositeDirection);

                    for (int k = 0; k < types.length(); ++k) {
                        int groupType = types.getInt(k);

                        if (connectionGroupMap != null && connectionGroupMap.containsKey(groupType)) {
                            Set<Integer> oppositeListId = connectionGroupMap.get(groupType);

                            // Add other to self
                            rule.addAvailableIds(direction, oppositeListId);

                            // Add self to other
                            for (Integer oppositeId : oppositeListId) {
                                Rule oppositeRule = rules.get(oppositeId);
                                oppositeRule.addAvailableId(oppositeDirection, id);
                            }
                        }
                    }
                }
            }
        }
    }

    public Set<Integer> makeAvailableList(JSONObject list) {
        Set<Integer> available = new HashSet<>();

        if (list.keySet().contains("all")) {
            available.addAll(rules.keySet());
        }

        if (list.keySet().contains("list")){
            JSONArray array = list.getJSONArray("list");
            for (int i = 0; i < array.length(); ++i){
                available.add(array.getInt(i));
            }
        }

        if (list.keySet().contains("range")){
            throw new RuntimeException ("Range not implemented yet");
        }

        return available;
    }

    @Override
    protected void internUnload() {
        rules.clear();
        initialRule = null;
    }

    private static <T> T getValue(Map<Vector2i, T> map, Vector2i vec){
        for (Map.Entry<Vector2i, T> entry : map.entrySet()){
            if (entry.getKey().x == vec.x && entry.getKey().y == vec.y)
                return entry.getValue();
        }

        return null;
    }

    public String getRecommendedTileset () { return recommendedTileset; }
    public int getNumberRuledTiles () { return numberRuledTiles; }

    public Rule getInitialRule () { return initialRule; }

    public Rule getRule(int chosenTile) {
        return rules.get(chosenTile);
    }

    // The initial rule, then each rule
    public String describe(){
        StringBuilder text = new StringBuilder("Initial rule :\n").append(initialRule.describe());
        for (Map.Entry<Integer, Rule> entry : rules.entrySet())
            text.append("Rule ").append(entry.getKey()).append(" :\n").append(entry.getValue().describe());
        return text.toString();
    }
}
