package com.ultron.app;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

final class ModelStore {
    static final int NONE = 0;
    static final int GOOD = 1;
    static final int BUSY = 2;
    static final int BAD = 3;

    static class Item {
        String name = "";
        String display = "";
        String label = "";
        String output = "";
        int state = NONE;
        long at = 0;

        boolean usable() {
            return state == GOOD || state == BUSY;
        }
    }

    static ArrayList<Item> load(Context c) {
        ArrayList<Item> out = new ArrayList<Item>();
        try {
            JSONArray arr = new JSONArray(Providers.itemsJson(c));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) continue;
                Item it = new Item();
                it.name = o.optString("name");
                it.display = o.optString("display", it.name);
                it.label = o.optString("label", "");
                it.output = o.optString("output", "");
                it.state = o.optInt("state", NONE);
                it.at = o.optLong("at", 0);
                out.add(it);
            }
        } catch (JSONException e) {
            // ignore
        }
        return out;
    }

    static void save(Context c, List<Item> items) {
        JSONArray arr = new JSONArray();
        for (Item it : items) {
            try {
                arr.put(new JSONObject()
                    .put("name", it.name).put("display", it.display)
                    .put("label", it.label).put("output", it.output)
                    .put("state", it.state).put("at", it.at));
            } catch (JSONException e) {
                // ignore
            }
        }
        Providers.setItemsJson(c, arr.toString());
    }
}
