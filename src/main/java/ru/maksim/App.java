package ru.maksim;

import groovy.xml.slurpersupport.NodeChild;
import groovy.xml.slurpersupport.GPathResult;
import org.apache.commons.lang3.tuple.Pair;

import java.sql.*;
import java.util.*;

public class App {
    private static final FileDownloader fileDownloader = new FileDownloader();

    public static void main(String[] args) {
        App app = new App();
        String tableNames = app.getTableNames();                       // 1-st method invoked
        System.out.println("Result getTableNames(): " + tableNames);
        String[] split = tableNames.split(",");
        for (String s : split) {
            String tableName = s.trim();
            String tableDDL = app.getTableDDL(tableName);              // 2-nd method invoked
            createTableInsertData(tableName, tableDDL);
        }
        app.update();                                                  // 3-rd method invoked
        for (String s : split) {
            String tableName = s.trim();
            app.update(tableName);                                     // 4-th method invoked
        }


        ConnectionPool.closePool();
    }


    public String getTableNames() {
        return getGPathResultAndTableNames().getRight();
    }

    public Pair<GPathResult, String> getGPathResultAndTableNames() {
        GPathResult gPathResult = fileDownloader.downloadXml();
        StringJoiner sj = new StringJoiner(", ");
        GPathResult shop = gPathResult.children();
        for (Object s : shop) {
            GPathResult element = (GPathResult) s;
            GPathResult children = element.children();
            for (Object ch : children) {
                GPathResult child = (GPathResult) ch;
                if (!child.children().isEmpty()) {
                    sj.add(child.name());
                }
            }
        }
        return Pair.of(shop, sj.toString());
    }

    public String getTableDDL(String tableName) {
        GPathResult shop = (GPathResult) fileDownloader.downloadXml().getProperty("shop");
        GPathResult table = (GPathResult) shop.getProperty(tableName);

        Pair<Map<String, Integer>, List<Map<String, String>>> pair = fillKeysDataFromXml(table);
        Map<String, Integer> keys = pair.getLeft();
        List<Map<String, String>> dataFromXml = pair.getRight();

        if (!keys.isEmpty()) {
            return generateSQLForCreateTableAndInsertRows(tableName, keys, dataFromXml);
        }
        return "";
    }

    public void update() {
        Pair<GPathResult, String> pair = getGPathResultAndTableNames();
        String[] split = pair.getRight().split(",");
        for (String s : split) {
            String tableName = s.trim();
            insertRowsWithNewIds(tableName, pair);
        }
    }

    void update(String tableName) {
        Pair<GPathResult, String> pair = getGPathResultAndTableNames();
        insertRowsWithNewIds(tableName, pair);
    }

    private void insertRowsWithNewIds(String tableName, Pair<GPathResult, String> pair) {
        Set<String> allIdsFromDb = getAllIds(tableName);
        GPathResult table = (GPathResult) pair.getLeft().getProperty(tableName);

        Pair<Map<String, Integer>, List<Map<String, String>>> mapListPair = fillKeysDataFromXml(table);
        Map<String, Integer> keys = mapListPair.getLeft();
        List<Map<String, String>> dataFromXml = mapListPair.getRight();

        if (!keys.isEmpty()) {
            StringBuilder sb = new StringBuilder();
            for (Map<String, String> map : dataFromXml) {
                if (!allIdsFromDb.contains(map.get("id"))) {
                    addInsertionRowinStringBuilder(map, sb, tableName);
                }
            }
            if (sb.length() > 0) {
                insertData(sb.toString());
            }
        }
    }

    private Pair<Map<String, Integer>, List<Map<String, String>>> fillKeysDataFromXml(GPathResult table) {
        Map<String, Integer> keys = new HashMap<>();
        List<Map<String, String>> dataFromXml = new ArrayList<>();

        for (Object ch : table.children()) {

            Map<String, String> row = new HashMap<>();

            NodeChild element = (NodeChild) ch;
            String name = element.name() + "_name";
            String nameValue = !element.localText().isEmpty() ? element.localText().get(0).replace("\"", "") : "";

            row.put(name, nameValue);
            fillKeys(keys, name, nameValue);

            Map<?, ?> attrs = element.attributes();
            for (Map.Entry<?, ?> entry : attrs.entrySet()) {
                row.put(entry.getKey().toString(), entry.getValue().toString());
                fillKeys(keys, entry.getKey().toString(), entry.getValue().toString());
            }

            StringJoiner sj = new StringJoiner(", ");
            for (Object o : element.children()) {
                NodeChild el = (NodeChild) o;
                if ("param".equals(el.name())) {
                    String param = el.attributes().get("name") + " : " + (!el.localText().isEmpty() ? el.localText().get(0).replace("\"", "").trim() : "");
                    sj.add(param);
                } else {
                    String value = !el.localText().isEmpty() ? el.localText().get(0).replace("\"", "").trim() : "";
                    row.put(el.name(), value);
                    fillKeys(keys, el.name(), value);
                }
            }
            row.put("params", sj.toString().trim());
            fillKeys(keys, "params", sj.toString().trim());
            dataFromXml.add(row);
        }
        return Pair.of(keys, dataFromXml);
    }

    public Set<String> getAllIds(String tableName) {
        Set<String> ids = new HashSet<>();
        String sql = "SELECT id FROM " + tableName;

        try (Connection connection = ConnectionPool.getConnection();
             PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                String id = rs.getString("id");
                ids.add(id);
            }

        } catch (SQLException e) {
            System.err.println("Ошибка выполнения SELECT: " + e.getMessage());
        }

        return ids;
    }

    private static String generateSQLForCreateTableAndInsertRows(String tableName, Map<String, Integer> keys, List<Map<String, String>> dataFromXml) {
        StringBuilder sb = new StringBuilder();
        sb.append("CREATE TABLE ")
                .append(tableName)
                .append(" (\n");

        for (Map.Entry<String, Integer> entry : keys.entrySet()) {
            sb.append(entry.getKey()).append(" VARCHAR(")
                    .append(Math.max(entry.getValue(), 255))
                    .append("),\n");
        }
        sb.append("PRIMARY KEY (id));");

        for (Map<String, String> map : dataFromXml) {
            addInsertionRowinStringBuilder(map, sb, tableName);
        }
        return sb.toString();
    }

    private static void addInsertionRowinStringBuilder(Map<String, String> map, StringBuilder sb, String tableName) {
        sb.append("\n\nINSERT INTO ")
                .append(tableName)
                .append(" (");

        StringJoiner stringJoiner1 = new StringJoiner(", ");
        StringJoiner stringJoiner2 = new StringJoiner(", ");
        for (Map.Entry<String, String> entry : map.entrySet()) {
            stringJoiner1.add(entry.getKey());
            stringJoiner2.add(!entry.getValue().isEmpty() ? "'" + entry.getValue() + "'" : "''");
        }
        sb.append(stringJoiner1)
                .append(") VALUES (")
                .append(stringJoiner2)
                .append(");");
    }

    private static void createTableInsertData(String tableName, String tableDDL) {
        try (Connection connection = ConnectionPool.getConnection()) {
            DatabaseMetaData meta = connection.getMetaData();
            ResultSet tables = meta.getTables(null, null, tableName, null);
            if (!tables.next()) {
                try (Statement statement = connection.createStatement()) {
                    statement.execute(tableDDL);
                }
            }
        } catch (SQLException e) {
            System.err.println("Ошибка: " + e.getMessage());
        }
    }

    private static void insertData(String tableDDL) {
        try (Connection connection = ConnectionPool.getConnection();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate(tableDDL);
        } catch (SQLException e) {
            throw new RuntimeException(e.getMessage());
        }
    }

    private static void fillKeys(Map<String, Integer> keys, String name, String nameValue) {
        if (keys.containsKey(name)) {
            keys.put(name, Math.max(keys.get(name), nameValue.length()));
        } else {
            keys.put(name, nameValue.length());
        }
    }


}
