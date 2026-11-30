package com.braseiro.dnd5e;
import org.json.JSONObject;
import org.json.JSONArray;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public final class DndTurnEngineTest {
 @Test public void realSearchUsesManualConsultAndHostInterruption()throws Exception{
   JSONObject scene=new JSONObject().put("location","Salão da Pousada").put("hex_id","DO40").put("clock_hour",15.5).put("weather","Garoa");
   String[] actions={"Antes de subir pro meu quarto, quero ficar quieto e tentar ouvir se alguém está me vigiando.",
      "Vou pro meu quarto descansar. Mas não sem antes me espreitar pelo corredor que dá acesso aos cômodos, para ter certeza de que o ajudante do estalajadeiro não está bisbilhotando.",
      "Antes de entrar, quero ouvir melhor. Ver se noto a presença de Bast. Achei aquele cara estranho. Parecia espionando."};
   for(String action:actions){
      DndTurnEngine.Request req=DndTurnEngine.route(action,"PLAYER_ACTION",scene,Collections.emptyList());
      assertEquals(DndTurnEngine.Route.SEARCH,req.route);
      assertTrue(DndTurnEngine.rules(req,"Narrador",action,false).searchRequired);
      assertTrue(DndTurnEngine.searchText(req,action).contains("Sabedoria (Percepção)"));
      JSONObject check=DndTurnEngine.planCheck(req,scene,"Kvothe");
      JSONObject e=DndTurnEngine.pendingEnvelope(check);
      assertTrue(MasterTestRequestGuard.isPreparedPendingCheck(e));
      assertFalse(MasterTestRequestGuard.requiresRemoteCorrection(action,e));
      assertTrue(DndTurnEngine.matchesCompiledCheck(check,e.getJSONObject("pending_test")));
      assertEquals(0,e.getJSONObject("scene_state").length());
      assertTrue(e.getString("narration").startsWith("Kvothe, você"));
      assertEquals("Salão da Pousada",scene.getString("location"));
      assertEquals(15.5,scene.getDouble("clock_hour"),0.0);
   }
 }
 @Test public void helpAndBoundRollDoNotReenterSearch(){
   String a="Antes de subir pro meu quarto, quero ficar quieto e tentar ouvir se alguém está me vigiando.";
   assertEquals(DndTurnEngine.Route.GM_HELP,DndTurnEngine.route(a,"GM_HELP",new JSONObject(),Collections.emptyList()).route);
   assertEquals(DndTurnEngine.Route.ROLL,DndTurnEngine.route("MECANICA_LOCAL_VERIFICADA: actor=Kvothe; roll_id=7. RESULTADO DE TESTE OBRIGATÓRIO: "+a,"PLAYER_ACTION",new JSONObject(),Collections.emptyList()).route);
 }
 @Test public void modifiedCheckCannotClaimHostAuthority()throws Exception{
   DndTurnEngine.Request r=new DndTurnEngine.Request("buscar","PLAYER_ACTION",DndTurnEngine.Route.SEARCH,false);
   JSONObject check=DndTurnEngine.planCheck(r,new JSONObject(),"Kvothe");
   JSONObject altered=new JSONObject(check.toString()).put("dc",5);
   assertFalse(DndTurnEngine.matchesCompiledCheck(check,altered));
   assertFalse(DndTurnEngine.matchesCompiledCheck(new JSONObject(),check));
 }
 @Test public void allFourCheckedSheetsAppearWhenOnlyFounderMembershipExists()throws Exception{
   java.util.List<JSONObject> active=new java.util.ArrayList<>();
   String[] names={"Kvothe","Auri","Wilem","Simmon"};
   for(int i=0;i<names.length;i++)active.add(new JSONObject().put("id",i+1).put("name",names[i]).put("active",1));
   java.util.List<JSONObject> members=new java.util.ArrayList<>();
   members.add(new JSONObject().put("actor_kind","hero").put("character_id",1).put("status","active"));
   assertEquals(4,PartyDirector.inPlayRoster(active,members).size());
   members.add(new JSONObject().put("actor_kind","hero").put("character_id",2).put("status","away"));
   assertEquals(3,PartyDirector.inPlayRoster(active,members).size());
   members.add(new JSONObject().put("actor_kind","hero").put("character_id",2).put("status","active"));
   assertEquals(4,PartyDirector.inPlayRoster(active,members).size());
 }
 @Test public void progressiveSpeechQueuesCompleteSentencesOnce(){
   StreamingNarrationSpeech voice=new StreamingNarrationSpeech();
   assertTrue(voice.drain("Kvothe, Kote fala",false).isEmpty());
   assertEquals(java.util.Arrays.asList("Kvothe, Kote fala."),voice.drain("Kvothe, Kote fala. Auri",false));
   assertTrue(voice.drain("Kvothe, Kote fala. Auri",false).isEmpty());
   assertEquals(java.util.Arrays.asList("Auri escuta!"),voice.drain("Kvothe, Kote fala. Auri escuta! Simmon",false));
   assertEquals(java.util.Arrays.asList("Simmon observa."),voice.drain("Kvothe, Kote fala. Auri escuta! Simmon observa.",true));
   assertTrue(voice.drain("Kvothe, Kote fala. Auri escuta! Simmon observa.",true).isEmpty());
   assertTrue(voice.drain("Outra cena.",true).isEmpty());assertFalse(voice.valid());
 }
 @Test public void scenePresenceIsNotWorldMemoryOrMention()throws Exception{
   JSONObject old=new JSONObject().put("present_npcs",new JSONArray().put("Kote").put("Bast").put("Abenthy").put("Corredor"));
   JSONObject env=new JSONObject().put("scene_state",new JSONObject().put("present_npcs",new JSONArray().put("Kote").put("Bast").put("Corredor")))
       .put("npc_updates",new JSONArray().put(new JSONObject().put("name","Abenthy").put("summary","Mencionado em conversa")));
   JSONArray present=ScenePresencePolicy.reconcile(old,env);
   assertEquals(2,present.length());assertFalse(present.toString().contains("Abenthy"));assertFalse(present.toString().contains("Corredor"));
   assertEquals(0,ScenePresencePolicy.reconcile(old,new JSONObject().put("scene_state",new JSONObject().put("present_npcs",new JSONArray()))).length());
   JSONArray returned=ScenePresencePolicy.reconcile(old,new JSONObject().put("npc_updates",new JSONArray()
       .put(new JSONObject().put("name","Abenthy").put("present",false))
       .put(new JSONObject().put("name","Novo viajante").put("present",true))));
   assertEquals(3,returned.length());assertFalse(returned.toString().contains("Abenthy"));
 }
 @Test public void reportedWaystoneSaveRepairsOnlyStalePresence()throws Exception{
   JSONObject scene=new JSONObject().put("hex_id","DO40").put("location","Pousada Marco do Percurso")
       .put("present_npcs",new JSONArray().put("Kote").put("Bast").put("Abenthy").put("Corredor"));
   assertEquals(2,ScenePresencePolicy.repairReportedWaystoneCast(scene,"Auri, você para antes do corredor.").length());
   assertEquals(3,ScenePresencePolicy.repairReportedWaystoneCast(scene,"Abenthy entra no salão.").length());
 }
 @Test public void stableRetryIdentity(){
   String id=DndTurnEngine.turnId("",false);
   assertEquals(id,DndTurnEngine.turnId(id,true));
   assertNotEquals(id,DndTurnEngine.turnId(id,false));
 }
}
