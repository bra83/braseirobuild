package com.braseiro.dnd5e;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
public class ActiveSearchAndTableVoiceTest {
 @Test public void listeningBeforeGoingToRoomCannotSkipCheck()throws Exception{
   String q="Antes de ir pro meu quarto, eu queria tentar ouvir alguma coisa pois estava desconfiado de que alguém poderia estar me vigiando.";
   assertTrue(DndActionCheckPolicy.activePerceptionSearch(q));
   assertEquals(FictionTurnIntent.Kind.CHARACTER_ACTION,FictionTurnIntent.classify(q));
   assertEquals("Percepção",DndActionCheckPolicy.suggestedSkill(q));
   assertTrue(DndActionCheckPolicy.missingRequiredResolution(q,new JSONObject(),false));
   assertTrue(MasterTestRequestGuard.requiresRemoteCorrection(q,new JSONObject()));
   JSONObject test=new JSONObject().put("required",true).put("ability","SAB").put("skill","Percepção").put("dc",15);
   JSONObject e=new JSONObject().put("protocol_version",1).put("narration","Kvothe, você se concentra nos sons. Faça um teste de Sabedoria (Percepção).").put("pending_test",test);
   assertFalse(DndActionCheckPolicy.missingRequiredResolution(q,e,false));
   assertFalse(MasterTestRequestGuard.requiresRemoteCorrection(q,e));
   test.put("skill","Furtividade");assertTrue(DndActionCheckPolicy.missingRequiredResolution(q,e,false));
   assertFalse(RuleRetrievalPolicy.decide("Narrador","PLAYER_ACTION",q,false,false).searchRequired);
   assertFalse(DndActionCheckPolicy.activePerceptionSearch("Estou ouvindo alguma coisa?"));
   assertTrue(MasterAdjudicationFeedback.isReview("Era pra vc ter pedido um teste de sabedoria (percepção)"));
   assertTrue(MasterAdjudicationFeedback.isReview("Não era pra eu ter feito um teste nessa cena?"));
   assertTrue(HumanMasterNarrativeProfile.turnInstruction(q,true).contains("Fale sempre COM quem está jogando"));
 }
}
