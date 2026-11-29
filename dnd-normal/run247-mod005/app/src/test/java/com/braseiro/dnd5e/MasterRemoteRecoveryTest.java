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
    @Test public void directSuccessUsesOnlyOneCall() throws Exception {
        List<String> calls=new ArrayList<>();
        MasterRemoteRecovery.Result result=MasterRemoteRecovery.run(MODELS,(m,r,t)->{calls.add(m+"/"+r);return OK;});
        assertEquals(Arrays.asList("primary/DIRECT"),calls);assertEquals(OK,result.text);
    }
    @Test public void rateLimitGoesDirectlyToApprovedReserve() throws Exception {
        List<String> calls=new ArrayList<>();
        MasterRemoteRecovery.Result result=MasterRemoteRecovery.run(MODELS,(m,r,t)->{
            calls.add(m+"/"+r);
            if("primary".equals(m))throw new MasterRemoteRecovery.Failure(429,"quota");
            return OK;
        });
        assertEquals(Arrays.asList("primary/DIRECT","lite/DIRECT"),calls);assertEquals("lite",result.model);
    }
    @Test public void twoBrokenPrimaryRoutesDoNotBlockReserve() throws Exception {
        List<String> calls=new ArrayList<>();int[] budget={0};
        MasterRemoteRecovery.Result result=MasterRemoteRecovery.run(MODELS,(m,r,t)->{
            calls.add(m+"/"+r);budget[0]+=t;
            return "primary".equals(m)?"{\"narration\":\"incompleta":OK;
        });
        assertEquals(Arrays.asList("primary/DIRECT","primary/STREAM","lite/DIRECT"),calls);
        assertTrue(budget[0]<180000);assertEquals(OK,result.text);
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
    @Test public void isolatedRemoteExecutor(){
        assertNotSame(AppExecutors.masterRemote(),AppExecutors.masterText());
        assertNotSame(AppExecutors.masterRemote(),AppExecutors.io());
    }
}
