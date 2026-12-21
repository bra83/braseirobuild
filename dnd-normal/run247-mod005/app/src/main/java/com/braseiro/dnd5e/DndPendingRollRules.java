package com.braseiro.dnd5e;

import org.json.JSONObject;
import java.util.Locale;

/** One host-authoritative calculation for the pending-test card, both roll paths and receipt. */
final class DndPendingRollRules {
    private DndPendingRollRules(){}
    static boolean isSave(JSONObject test){
        String kind=test.optString("type","ability").trim().toLowerCase(Locale.ROOT).replace(' ','_').replace('-','_');
        return "save".equals(kind)||"saving_throw".equals(kind)||"salvaguarda".equals(kind);
    }
    static String kind(JSONObject test){
        if(isSave(test))return "save";
        String value=test.optString("type","ability").trim().toLowerCase(Locale.ROOT);
        return value.isEmpty()?"ability":value;
    }
    static String abilityKey(String ability){
        String n=FictionTurnIntent.fold(ability);
        if(n.matches("str|strength|forca"))return "str";
        if(n.matches("dex|dexterity|destreza"))return "dex";
        if(n.matches("con|constitution|constituicao"))return "con";
        if(n.matches("int|intelligence|inteligencia"))return "int";
        if(n.matches("wis|wisdom|sabedoria"))return "wis";
        if(n.matches("cha|charisma|carisma"))return "cha";
        return n;
    }
    static String mode(JSONObject test){return DiceRollSpec.parse("d20",test.optString("mode","Normal")).mode;}
    static String skill(JSONObject test){return isSave(test)?"":test.optString("skill");}
    static int modifier(DndRulesEngine engine,JSONObject actor,JSONObject test,JSONObject scene){
        JSONObject npc=test.optJSONObject(DndPendingNpcSave.FIELD);
        if(npc!=null)return npc.optInt("modifier");
        String ability=test.optString("ability");
        if(isSave(test))return engine.savingThrowBonus(actor,ability);
        return engine.d20CheckBonus(actor,ability,skill(test))+WilemCookbookEffectRules.skillBonus(actor,ability,skill(test),scene);
    }
    static String modifierSource(JSONObject test){
        JSONObject npc=test.optJSONObject(DndPendingNpcSave.FIELD);
        if(npc!=null)return npc.optString("source");
        if(isSave(test))return "sheet_save:"+test.optString("ability");
        return skill(test).trim().isEmpty()?"sheet_ability:"+test.optString("ability"):"sheet_skill:"+skill(test);
    }
    static String label(JSONObject test){
        String ability=test.optString("ability","Atributo"),skill=skill(test);
        return isSave(test)?"Salvaguarda de "+ability:ability+(skill.isEmpty()?"":" ("+skill+")");
    }
    static String explanation(JSONObject test){
        return isSave(test)?"Proficiência de salvaguarda e condições da ficha.":"Atributo, proficiência de perícia e condições da ficha.";
    }
}
