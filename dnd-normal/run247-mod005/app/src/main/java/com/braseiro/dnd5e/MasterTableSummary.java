package com.braseiro.dnd5e;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Read-only character overview for the table. Never infer missing balances or spend resources. */
final class MasterTableSummary {
    private MasterTableSummary() {}
    static final String[] DISPLAY_LABELS={"Só nomes","Resumo","Detalhado"};
    static int displayMode(int stored){return stored>=0&&stored<DISPLAY_LABELS.length?stored:0;}
    static String displayDetails(JSONObject hero,String control,int stored){
        int mode=displayMode(stored);
        if(mode==0||hero==null)return "";
        String full=line(hero,control);
        if(mode==2)return full;
        int newline=full.indexOf('\n');
        return newline<0?full:full.substring(0,newline);
    }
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
        List<String> attributes=new ArrayList<>();
        String[] attributeKeys={"str","dex","con","int_score","wis","cha"}, labels={"FOR","DES","CON","INT","SAB","CAR"};
        for(int i=0;i<attributeKeys.length;i++){
            String key=attributeKeys[i];if(hero.has(key)&&!hero.isNull(key))attributes.add(labels[i]+" "+hero.optInt(key));
            else if(sheet.has(key)&&!sheet.isNull(key))attributes.add(labels[i]+" "+sheet.optInt(key));
        }
        if(!attributes.isEmpty())out.append("\n").append(join(attributes," • "));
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
        if(ledger==null){
            String equipment=recordedText(hero,sheet,"equipment");
            if(!equipment.isEmpty())out.append("\nEquipamento registrado: ").append(equipment);
        }
        String prof=recordedText(hero,sheet,"proficiencies");String skills=recordedText(sheet,hero,"skills");
        if(!skills.isEmpty())out.append("\nPerícias: ").append(skills);
        else if(!prof.isEmpty())out.append("\nProficiências: ").append(prof);
        String spells=recordedText(hero,sheet,"spells");
        if(!spells.isEmpty())out.append("\nMagias registradas: ").append(spells);
        String conditions=hero.optString("conditions",sheet.optString("conditions","")).trim();
        if(!conditions.isEmpty() && !"[]".equals(conditions) && !"{}".equals(conditions)) out.append("\nCondições: ").append(conditions);
        return out.toString();
    }
    private static String recordedText(JSONObject first,JSONObject second,String field){
        String value=first.optString(field,"").trim();
        if(value.isEmpty()||"[]".equals(value)||"{}".equals(value)||"null".equals(value))value=second.optString(field,"").trim();
        if(value.isEmpty()||"[]".equals(value)||"{}".equals(value)||"null".equals(value))return "";
        if(value.startsWith("["))try{
            JSONArray entries=new JSONArray(value);
            List<String> names=new ArrayList<>();
            for(int i=0;i<entries.length();i++){
                Object item=entries.opt(i);
                String name=item instanceof JSONObject?((JSONObject)item).optString("name",((JSONObject)item).optString("label","")):(item instanceof String?(String)item:"");
                if(!name.trim().isEmpty())names.add(name.trim());
            }
            value=join(names,", ");
        }catch(Exception ignored){}
        if(value.startsWith("{")||value.startsWith("["))return "";
        value=value.replaceAll("\\s+"," ");
        // Summary only; never claim this is the complete spell or proficiency list.
        if(value.length()>380)value=value.substring(0,380).trim()+"… (ver ficha)";
        return value;
    }
    private static String join(List<String> parts,String separator) {
        StringBuilder b=new StringBuilder();
        for(String part:parts){if(b.length()>0)b.append(separator);b.append(part);}
        return b.toString();
    }
}
