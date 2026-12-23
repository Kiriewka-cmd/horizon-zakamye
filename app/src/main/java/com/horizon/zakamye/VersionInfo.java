package com.horizon.zakamye;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** Содержимое version.json. Обязательное поле только version; остальное необязательно:
 *  {"version":45,"zip":true,"name":"Новые машины","changes":["новые машины","фикс управления"],"size":576000000,"unpacked":640000000} */
final class VersionInfo {
    int version;
    boolean zip;
    String name = "";
    List<String> changes = new ArrayList<>();
    long size, unpacked;

    static VersionInfo parse(String json) {
        VersionInfo v = new VersionInfo();
        try {
            JSONObject o = new JSONObject(json.trim());
            v.version = o.getInt("version");
            v.zip = o.optBoolean("zip", false);
            v.name = o.optString("name", o.optString("title", "")).trim();
            v.size = o.optLong("size", 0);
            v.unpacked = o.optLong("unpacked", 0);
            Object ch = o.opt("changes");
            if (ch instanceof JSONArray) {
                JSONArray a = (JSONArray) ch;
                for (int i = 0; i < a.length(); i++) { String s = a.optString(i, "").trim(); if (!s.isEmpty()) v.changes.add(s); }
            } else if (ch instanceof String) {
                for (String s : ((String) ch).split("[\\n;]")) { s = s.trim(); if (!s.isEmpty()) v.changes.add(s); }
            }
        } catch (Exception e) {
            v.version = Integer.parseInt(json.replaceAll("[^0-9]", ""));
        }
        return v;
    }

    /** «новые машины, фикс управления» */
    String summary() {
        StringBuilder sb = new StringBuilder();
        for (String c : changes) { if (sb.length() > 0) sb.append(", "); sb.append(c); }
        return sb.toString();
    }

    /** «v45 «Новые машины»» */
    String title() { return "v" + version + (name.isEmpty() ? "" : " «" + name + "»"); }

    /** «v45 «Новые машины»: новые машины, фикс управления» */
    String headline() {
        String sum = summary();
        return sum.isEmpty() ? title() : title() + ": " + sum;
    }
}
