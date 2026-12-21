package com.braseiro.dnd5e;

import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class MasterSupportCanonicalBonusTest {
    @Test public void adviceUsesSameBonusAsTheActualPendingRoll()throws Exception{
        JSONObject hero=new JSONObject().put("name","Kvothe").put("level",3).put("str",9).put("int_score",17)
            .put("proficiencies","Investigação").put("rules_source",DndRulesEngine.PROFILE_2024);
        JSONObject scene=new JSONObject();
        DndRulesEngine engine=new DndRulesEngine();
        assertEquals(-1,MasterSupportPanelEngine.canonicalSkillBonus(hero,"Atletismo",scene));
        assertEquals(engine.d20CheckBonus(hero,"Inteligência","Investigação")+WilemCookbookEffectRules.skillBonus(hero,"Inteligência","Investigação",scene),
            MasterSupportPanelEngine.canonicalSkillBonus(hero,"Investigação",scene));
    }
}
