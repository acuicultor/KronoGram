package org.telegram.messenger;

import android.text.TextUtils;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class KronoAiPrompt {

    public static final int SCOPE_BOTH = 0;
    public static final int SCOPE_MESSAGE = 1;
    public static final int SCOPE_DRAFT = 2;

    public String id;
    public String title;
    public String instruction;
    public int scope;

    public KronoAiPrompt() {
        this.id = UUID.randomUUID().toString();
        this.title = "";
        this.instruction = "";
        this.scope = SCOPE_BOTH;
    }

    public KronoAiPrompt(String id, String title, String instruction, int scope) {
        this.id = TextUtils.isEmpty(id) ? UUID.randomUUID().toString() : id;
        this.title = title != null ? title.trim() : "";
        this.instruction = instruction != null ? instruction.trim() : "";
        if (scope < SCOPE_BOTH || scope > SCOPE_DRAFT) {
            this.scope = SCOPE_BOTH;
        } else {
            this.scope = scope;
        }
    }

    public boolean appliesToMessage() {
        return scope == SCOPE_BOTH || scope == SCOPE_MESSAGE;
    }

    public boolean appliesToDraft() {
        return scope == SCOPE_BOTH || scope == SCOPE_DRAFT;
    }

    public JSONObject toJson() {
        JSONObject obj = new JSONObject();
        try {
            obj.put("id", id);
            obj.put("title", title);
            obj.put("instruction", instruction);
            obj.put("scope", scope);
        } catch (Exception ignore) {
        }
        return obj;
    }

    public static KronoAiPrompt fromJson(JSONObject obj) {
        if (obj == null) {
            return null;
        }
        String title = obj.optString("title", "").trim();
        String instruction = obj.optString("instruction", "").trim();
        if (TextUtils.isEmpty(title) || TextUtils.isEmpty(instruction)) {
            return null;
        }
        String id = obj.optString("id", "");
        int scope = obj.optInt("scope", SCOPE_BOTH);
        return new KronoAiPrompt(id, title, instruction, scope);
    }

    public static ArrayList<KronoAiPrompt> parseList(String rawJson) {
        ArrayList<KronoAiPrompt> list = new ArrayList<>();
        if (TextUtils.isEmpty(rawJson)) {
            return list;
        }
        try {
            JSONArray arr = new JSONArray(rawJson);
            for (int i = 0; i < arr.length(); i++) {
                KronoAiPrompt prompt = fromJson(arr.optJSONObject(i));
                if (prompt != null) {
                    list.add(prompt);
                }
            }
        } catch (Exception ignore) {
        }
        return list;
    }

    public static String serializeList(List<KronoAiPrompt> prompts) {
        JSONArray arr = new JSONArray();
        if (prompts != null) {
            for (int i = 0; i < prompts.size(); i++) {
                KronoAiPrompt prompt = prompts.get(i);
                if (prompt != null && !TextUtils.isEmpty(prompt.title) && !TextUtils.isEmpty(prompt.instruction)) {
                    arr.put(prompt.toJson());
                }
            }
        }
        return arr.toString();
    }
}
