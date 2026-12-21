package com.braseiro.dnd5e;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class MasterTableSummaryTest {
    @Test public void summaryReflectsRecordedStateWithoutInventingOrMutating()throws Exception{
        JSONObject sheet=new JSONObject()
                .put("spell_slots_current",new JSONArray().put(3).put(1))
                .put("spell_slots_max",new JSONArray().put(4).put(2))
                .put("class_resources",new JSONObject().put("forma_selvagem",new JSONObject().put("current",1).put("max",2)))
                .put("gold",59)
                .put("inventory_ledger",new JSONArray().put(new JSONObject().put("name","Besta leve").put("quantity",1))
                        .put(new JSONObject().put("name","Ração").put("quantity",0)));
        JSONObject hero=new JSONObject().put("name","Druida").put("class_name","Druida").put("level",3)
                .put("hp",24).put("max_hp",24).put("ac",15).put("sheet_json",sheet.toString());
        String before=hero.toString();
        String output=MasterTableSummary.line(hero,"curated");
        assertTrue(output.contains("Mestre com curadoria"));
        assertTrue(output.contains("PV 24/24"));
        assertTrue(output.contains("CA 15"));
        assertTrue(output.contains("Magia 1º: 3/4"));
        assertTrue(output.contains("Magia 2º: 1/2"));
        assertTrue(output.contains("forma selvagem 1/2"));
        assertTrue(output.contains("59 PO"));
        assertTrue(output.contains("1× Besta leve"));
        assertFalse(output.contains("Ração"));
        assertEquals(before,hero.toString());
    }

    @Test public void missingDataDoesNotFabricateHpGoldOrSlots()throws Exception{
        String output=MasterTableSummary.line(new JSONObject().put("name","Personagem"),"manual");
        assertEquals("Você",output);
    }
    @Test public void summaryShowsRecordedAbilitiesSpellsAndLegacyEquipment()throws Exception{
        JSONObject sheet=new JSONObject().put("skills","Arcanismo; Investigação").put("spells",new JSONArray().put("Raio de Gelo").put("Escudo"));
        JSONObject hero=new JSONObject().put("name","Kvothe").put("int_score",17).put("str",8).put("equipment","Cajado; Grimório").put("sheet_json",sheet.toString());
        String line=MasterTableSummary.line(hero,"manual");
        assertTrue(line.contains("INT 17"));
        assertTrue(line.contains("FOR 8"));
        assertTrue(line.contains("Arcanismo; Investigação"));
        assertTrue(line.contains("Raio de Gelo, Escudo"));
        assertTrue(line.contains("Cajado; Grimório"));
        assertFalse(line.contains("SAB 10"));
    }
}
