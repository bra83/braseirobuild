package com.braseiro.dnd5e;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Read-only character overview for the table. Never infer missing balances or spend resources. */
final class MasterTableSummary {
    private MasterTableSummary() {}
    static String line(JSONObject hero, String control) {
        if (hero == null) return "";
        JSONObject sheet = hero.optJSONObject("sheet_json");
        if (sheet == null) try { sheet = new JSONObject(hero.optString("sheet_json", "{}")); }
        catch (Exception invalid) { sheet = new JSONObject(); }
        String mode = "companion".equals(control) ? "Mestre com autonomia" :
                "curated".equals(control) ? "Mestre com curadoria" : "Você";
        List<String> facts = new ArrayList<>();
        String cls = hero.optString("class_name", sheet.optString("class_name", ""));
        if (!cls.isEmpty()) facts.add(cls + (hero.has("level") ? " · nível " + hero.optInt("level") : ""));
        facts.add(mode);
        if (hero.has("hp") && hero.has("max_hp")) facts.add("PV " + hero.optInt("hp") + "/" + hero.optInt("max_hp"));
        if (hero.has("ac")) facts.add("CA " + hero.optInt("ac"));
        if (sheet.has("temp_hp") && sheet.optInt("temp_hp") > 0) facts.add("PV temporários " + sheet.optInt("temp_hp"));
        StringBuilder out = new StringBuilder(join(facts, " • "));
        List<String> resources = new ArrayList<>();
        JSONArray current = sheet.optJSONArray("spell_slots_current"), max = sheet.optJSONArray("spell_slots_max");
        if (current != null && max != null) for (int i=0; i<Math.min(current.length(), max.length()); i++) {
            if (max.optInt(i, 0) > 0) resources.add("Magia " + (i+1) + "º: " + current.optInt(i) + "/" + max.optInt(i));
        }
        for (String bucket : new String[]{"class_resources", "subclass_resources", "species_resources", "volo_feat_resources", "feat_resources"}) {
            JSONObject entries = sheet.optJSONObject(bucket);
            if (entries == null) continue;
            Iterator<String> keys=entries.keys();
            while (keys.hasNext()) {
                String key=keys.next();
                JSONObject entry=entries.optJSONObject(key);
                if (entry != null && entry.has("current") && entry.has("max"))
                    resources.add(entry.optString("label", key.replace('_',' ')) + " " +
                            entry.optInt("current") + "/" + entry.optInt("max"));
            }
        }
        if (sheet.has("hit_dice_max") && sheet.has("hit_dice_spent"))
            resources.add("Dados de vida " + Math.max(0, sheet.optInt("hit_dice_max") - sheet.optInt("hit_dice_spent")) + "/" + sheet.optInt("hit_dice_max"));
        JSONObject pact = sheet.optJSONObject("pact_magic");
        if (pact != null && pact.has("current") && pact.has("max")) resources.add("Pacto " + pact.optInt("current") + "/" + pact.optInt("max"));
        if (!resources.isEmpty()) out.append("\nRecursos: ").append(join(resources, " • "));
        List<String> balances = new ArrayList<>();
        if (sheet.has("xp")) balances.add("XP " + sheet.optString("xp"));
        else if (hero.has("xp")) balances.add("XP " + hero.optString("xp"));
        if (sheet.has("gold")) balances.add(sheet.optString("gold") + " PO");
        else if (hero.has("gold")) balances.add(hero.optString("gold") + " PO");
        if (!balances.isEmpty()) out.append("\n").append(join(balances, " • "));
        JSONArray ledger=sheet.optJSONArray("inventory_ledger");
        List<String> items=new ArrayList<>();
        int other=0;
        if (ledger != null) for (int i=0;i<ledger.length();i++) {
            JSONObject item=ledger.optJSONObject(i);
            if (item==null || item.optInt("quantity",0)<=0 || item.optString("name","").trim().isEmpty()) continue;
            if(items.size()<8) items.add(item.optInt("quantity")+"× "+item.optString("name"));
            else other++;
        }
        if(!items.isEmpty()) out.append("\nInventário: ").append(join(items, ", ")).append(other>0?" (+ "+other+" tipos na ficha)":"");
        String conditions=hero.optString("conditions",sheet.optString("conditions","")).trim();
        if(!conditions.isEmpty() && !"[]".equals(conditions) && !"{}".equals(conditions)) out.append("\nCondições: ").append(conditions);
        return out.toString();
    }
    private static String join(List<String> parts,String separator) {
        StringBuilder b=new StringBuilder();
        for(String part:parts){if(b.length()>0)b.append(separator);b.append(part);}
        return b.toString();
    }
}
