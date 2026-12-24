package com.braseiro.dnd5e;
import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class MasterRemoteRecoveryTest {
    private static final String OK="{\"narration\":\"Kvothe, Kote responde.\"}";
    private static final List<String> MODELS=Arrays.asList("primary","lite");
    @Test public void streamSuccessUsesOnlyOneCall() throws Exception {
        List<String> calls=new ArrayList<>();
        MasterRemoteRecovery.Result result=MasterRemoteRecovery.run(MODELS,(m,r,t)->{calls.add(m+"/"+r);return OK;});
        assertEquals(Arrays.asList("primary/STREAM"),calls);assertEquals(OK,result.text);
    }
    @Test public void rateLimitGoesToApprovedStreamingReserve() throws Exception {
        List<String> calls=new ArrayList<>();
        MasterRemoteRecovery.Result result=MasterRemoteRecovery.run(MODELS,(m,r,t)->{
            calls.add(m+"/"+r);
            if("primary".equals(m))throw new MasterRemoteRecovery.Failure(429,"quota");
            return OK;
        });
        assertEquals(Arrays.asList("primary/STREAM","lite/STREAM"),calls);assertEquals("lite",result.model);
    }
    @Test public void twoBrokenPrimaryRoutesDoNotBlockReserve() throws Exception {
        List<String> calls=new ArrayList<>();int[] budget={0};
        MasterRemoteRecovery.Result result=MasterRemoteRecovery.run(MODELS,(m,r,t)->{
            calls.add(m+"/"+r);budget[0]+=t;
            return "primary".equals(m)?"{\"narration\":\"incompleta":OK;
        });
        assertEquals(Arrays.asList("primary/STREAM","primary/DIRECT","lite/STREAM"),calls);
        assertTrue(budget[0]<=235000);assertEquals(OK,result.text);
    }
    @Test public void invalidAuthenticationDoesNotWasteMoreCalls() throws Exception {
        int[] count={0};
        try{MasterRemoteRecovery.run(MODELS,(m,r,t)->{count[0]++;throw new MasterRemoteRecovery.Failure(401,"auth");});fail();}
        catch(MasterRemoteRecovery.Failure e){assertEquals(401,e.status);}
        assertEquals(1,count[0]);
    }
    @Test public void thoughtTextNeverContaminatesEnvelope() throws Exception {
        JSONObject response=new JSONObject("{\"candidates\":[{\"finishReason\":\"STOP\",\"content\":{\"parts\":[{\"thought\":true,\"text\":\"internal\"},{\"text\":\"abc\"},{\"text\":\"def\"}]}}]}");
        assertEquals("abcdef",MasterRemoteRecovery.visibleText(response));
    }
    @Test public void interruptedVisibleStreamNeverRetriesOrChangesModel() throws Exception {
        List<String> calls=new ArrayList<>();
        try{MasterRemoteRecovery.run(MODELS,(m,r,t)->{calls.add(m+"/"+r);throw new MasterRemoteRecovery.PartialFailure(new java.io.EOFException());});fail();}
        catch(MasterRemoteRecovery.PartialFailure expected){}
        assertEquals(Arrays.asList("primary/STREAM"),calls);
    }
    @Test public void revokedPreviewRetriesExactlyOnceOnSameModel()throws Exception{
        List<String> log=new ArrayList<>();
        MasterRemoteRecovery.Result result=MasterRemoteRecovery.runPreview(MODELS,(m,r,t)->{
            log.add(m+"/"+r);
            if(r==MasterRemoteRecovery.Route.STREAM)throw new MasterRemoteRecovery.PartialFailure(new java.io.EOFException());
            return OK;
        },()->log.add("clear"));
        assertEquals(OK,result.text);
        assertEquals(Arrays.asList("primary/STREAM","clear","primary/DIRECT"),log);
    }
    @Test public void partialErrorsNeverCommitTruncatedOrRetryBlocked()throws Exception{
        for(int code:new int[]{400,401,403,429,0,503}){
            List<String> log=new ArrayList<>();
            try{
                MasterRemoteRecovery.runPreview(MODELS,(m,r,t)->{
                    log.add(m+"/"+r);
                    if(r==MasterRemoteRecovery.Route.STREAM)throw new MasterRemoteRecovery.PartialFailure(new MasterRemoteRecovery.Failure(code,"interrupted"));
                    return "{";
                },()->{});
                fail();
            }catch(MasterRemoteRecovery.Failure expected){}
            assertEquals(code==0||code==503?2:1,log.size());
        }
    }
    private static String event(String text,boolean thought)throws Exception {
        org.json.JSONArray parts=new org.json.JSONArray();
        if(thought)parts.put(new JSONObject().put("thought",true).put("text","secret"));
        parts.put(new JSONObject().put("text",text));
        JSONObject content=new JSONObject().put("parts",parts);
        return new JSONObject().put("candidates",new org.json.JSONArray().put(new JSONObject().put("content",content))).toString();
    }
    @Test public void sseDeliversVisibleFragmentsBeforeEnvelopeCompletes() throws Exception {
        StringBuilder full=new StringBuilder(); List<String> received=new ArrayList<>();
        GeminiService.appendMasterStreamEvent(event("{\"narration\":\"Kvothe, olhe.",true),full,received::add);
        assertEquals(1,received.size());assertFalse(RemoteMasterTransportPolicy.completeEnvelope(received.get(0)));
        GeminiService.appendMasterStreamEvent(event(" Kote responde.\"}",false),full,received::add);
        assertEquals(2,received.size());assertTrue(RemoteMasterTransportPolicy.completeEnvelope(full.toString()));
        assertEquals("{\"narration\":\"Kvothe, olhe. Kote responde.\"}",full.toString());
    }
    @Test public void firstTokenTimeoutUsesStreamingReserve()throws Exception{
        List<String> calls=new ArrayList<>();
        MasterRemoteRecovery.Result result=MasterRemoteRecovery.run(MODELS,(m,r,t)->{
            calls.add(m+"/"+r);if("primary".equals(m))throw new java.net.SocketTimeoutException();return OK;
        });
        assertEquals(Arrays.asList("primary/STREAM","lite/STREAM"),calls);assertEquals("lite",result.model);
    }
    @Test public void legacyTransportPreservesDirectFirst()throws Exception{
        List<String> calls=new ArrayList<>();
        MasterRemoteRecovery.runLegacy(MODELS,(m,r,t)->{calls.add(m+"/"+r);return OK;});
        assertEquals(Arrays.asList("primary/DIRECT"),calls);
    }
    @Test public void simultaneousRoundRecoversIncompleteStreamWithoutPublishingItsDraft()throws Exception{
        List<String> calls=new ArrayList<>();int[] total={0};
        MasterRemoteRecovery.Result result=MasterRemoteRecovery.runBatch(MODELS,(m,r,t)->{
            calls.add(m+"/"+r);total[0]+=t;
            if(r==MasterRemoteRecovery.Route.STREAM)throw new java.io.EOFException("SSE cortado após texto");
            return OK;
        });
        assertEquals(Arrays.asList("primary/STREAM","primary/DIRECT"),calls);
        assertEquals(OK,result.text);assertTrue(total[0]<240000);
        assertFalse(RemoteMasterTransportPolicy.expired(0,0,210000,true));
    }
    @Test public void simultaneousRoundDoesNotRetryAuthenticationOrSpendQuotaOnSameUnavailableModel()throws Exception{
        List<String> calls=new ArrayList<>();
        try{MasterRemoteRecovery.runBatch(MODELS,(m,r,t)->{calls.add(m);throw new MasterRemoteRecovery.Failure(401,"auth");});fail();}
        catch(MasterRemoteRecovery.Failure e){assertEquals(401,e.status);}
        assertEquals(Arrays.asList("primary"),calls);calls.clear();
        MasterRemoteRecovery.Result recovered=MasterRemoteRecovery.runBatch(MODELS,(m,r,t)->{
            calls.add(m+"/"+r);if("primary".equals(m))throw new MasterRemoteRecovery.Failure(429,"quota");return OK;
        });
        assertEquals(Arrays.asList("primary/STREAM","lite/DIRECT"),calls);assertEquals(OK,recovered.text);
    }
    @Test public void directSceneDoesNotStartAStreamOrNeedExtraQuota()throws Exception{
        List<String> calls=new ArrayList<>();
        MasterRemoteRecovery.Result story=MasterRemoteRecovery.directTurn(MODELS,(m,r,t)->{
            calls.add(m+"/"+r);
            return OK;
        },()->{throw new AssertionError("unexpected retry");});
        assertEquals(Arrays.asList("primary/DIRECT"),calls);
        assertEquals(OK,story.text);
    }
    @Test public void directFailureNeverSplicesOrPublishes1323CharacterDraft()throws Exception{
        List<String> calls=new ArrayList<>();
        String draft="{\"narration\":\""+new String(new char[1323]).replace((char)0,'a');
        MasterRemoteRecovery.Result story=MasterRemoteRecovery.directTurn(MODELS,(m,r,t)->{
            calls.add(m+"/"+r);
            return calls.size()==1?draft:OK;
        },()->true);
        assertEquals(Arrays.asList("primary/DIRECT","primary/DIRECT"),calls);
        assertEquals(OK,story.text);
    }
    @Test public void directTurnStopsOnAuthBlockedOrExhaustedBudget()throws Exception{
        for(int code:new int[]{400,401,403,429,503}){
            List<String> calls=new ArrayList<>();
            try{
                MasterRemoteRecovery.directTurn(MODELS,(m,r,t)->{
                    calls.add(m+"/"+r);
                    throw new MasterRemoteRecovery.Failure(code,"failure");
                },()->code<429);
                fail();
            }catch(MasterRemoteRecovery.Failure failure){assertEquals(code,failure.status);}
            assertEquals(Arrays.asList("primary/DIRECT"),calls);
        }
    }
    @Test public void directTurnRejectsRepeatedIncompleteOutput()throws Exception{
        List<String> calls=new ArrayList<>();
        try{
            MasterRemoteRecovery.directTurn(MODELS,(m,r,t)->{calls.add(m+"/"+r);return "{";},()->true);
            fail();
        }catch(MasterRemoteRecovery.Failure expected){}
        assertEquals(Arrays.asList("primary/DIRECT","primary/DIRECT"),calls);
    }
    @Test public void maxTokensRetainsCurrentDeclarationAndGetsLargerBudget()throws Exception{
        org.json.JSONArray messages=new org.json.JSONArray();
        for(int i=0;i<6;i++){
            messages.put(MasterConversationHistory.message("user","Pergunta de um turno antigo "+i));
            messages.put(MasterConversationHistory.message("model","Uma resposta completa de um turno antigo "+i));
        }
        messages.put(MasterConversationHistory.message("user","Simmon: escuto os passos"));
        JSONObject original=new JSONObject().put("generationConfig",new JSONObject().put("maxOutputTokens",1800))
            .put("contents",messages).put("systemInstruction",MasterConversationHistory.message("system","Estado atual"));
        List<Integer> caps=new ArrayList<>();
        MasterRemoteRecovery.Result result=MasterRemoteRecovery.directTurn(Arrays.asList("gemini-3.5-flash"),(m,r,t)->{
            JSONObject request=GeminiService.turnBody(original,m,!caps.isEmpty());
            JSONObject payload=GeminiService.prepareBodyForModel(m,request);
            GeminiService.applyTurnThinking(payload,m);
            JSONObject config=payload.getJSONObject("generationConfig");
            assertEquals("LOW",config.getJSONObject("thinkingConfig").getString("thinkingLevel"));
            caps.add(config.getInt("maxOutputTokens"));
            if(caps.size()==1)return MasterRemoteRecovery.visibleText(new JSONObject().put("candidates",
                new org.json.JSONArray().put(new JSONObject().put("finishReason","MAX_TOKENS"))));
            assertEquals(3,request.getJSONArray("contents").length());
            assertEquals(messages.getJSONObject(12).toString(),request.getJSONArray("contents").getJSONObject(2).toString());
            assertTrue(request.getJSONObject("systemInstruction").toString().contains("Estado atual"));
            assertTrue(GeminiService.turnChars(request)<GeminiService.turnChars(original));
            return OK;
        },()->true);
        assertEquals(OK,result.text);
        assertEquals(Arrays.asList(16384,32768),caps);
        assertEquals(13,messages.length());
    }
    @Test public void recoveryBudgetUsesActualTextNotDoubleTheFullHttpPayload(){
        assertEquals("",RemoteMasterTransportPolicy.budgetProblem(2,90000,55000,35000));
        assertTrue(RemoteMasterTransportPolicy.budgetProblem(2,89999,55000,35000).contains("Faltam 1 "));
        assertTrue(RemoteMasterTransportPolicy.budgetProblem(1,90000,55000,35000).contains("chamadas"));
    }
    @Test public void isolatedRemoteExecutor(){
        assertNotSame(AppExecutors.masterRemote(),AppExecutors.masterText());
        assertNotSame(AppExecutors.masterRemote(),AppExecutors.io());
    }
}
