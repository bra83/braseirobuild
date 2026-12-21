package com.braseiro.dnd5e;

import java.lang.management.ManagementFactory;
import java.lang.management.MonitorInfo;
import java.lang.management.ThreadInfo;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

/** Regression for the bootstrap/backup lock inversion in the December 21 CI thread dump. */
public class CompiledContentRegistryConcurrencyTest {
    @Test(timeout=10000) public void evidenceRegistrationNeverHoldsSeparateMonitorWhileWaitingForMechanics() throws Exception {
        JSONObject evidence=new JSONObject().put("evidence_id","qa-lock-probe")
            .put("content_kind","subclass").put("content_name","Circle of Stars")
            .put("source_book","QA fixture").put("source_locator","QA fixture only")
            .put("source_sha256","aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa");
        JSONObject basis=new JSONObject().put("source_type","reviewed_evidence")
            .put("evidence_id","qa-lock-probe");
        JSONObject before=AuthorizedMechanicalEvidenceRegistry.snapshot();
        CountDownLatch entering=new CountDownLatch(1);
        AtomicReference<Throwable> error=new AtomicReference<>();
        Thread worker=new Thread(() -> {
            entering.countDown();
            try { assertTrue(AuthorizedMechanicalEvidenceRegistry.registerReviewed(evidence).optBoolean("registered")); }
            catch(Throwable t) { error.set(t); }
        },"evidence-restore-regression");
        worker.setDaemon(true);
        try {
            synchronized(CompiledContentMechanicsEngine.class) {
                worker.start();
                assertTrue("Worker never attempted registration",entering.await(2,TimeUnit.SECONDS));
                long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(3);
                while(worker.getState()!=Thread.State.BLOCKED && worker.isAlive() && System.nanoTime()<deadline)
                    Thread.sleep(5);
                assertEquals("Registration must share the mechanics lock",Thread.State.BLOCKED,worker.getState());
                ThreadInfo[] infos=ManagementFactory.getThreadMXBean().getThreadInfo(new long[]{worker.getId()},true,false);
                assertNotNull(infos[0]);
                assertEquals(Thread.currentThread().getId(),infos[0].getLockOwnerId());
                for(MonitorInfo held:infos[0].getLockedMonitors()) {
                    assertNotEquals("Evidence must not retain its own monitor while waiting for mechanics",
                        System.identityHashCode(AuthorizedMechanicalEvidenceRegistry.class),held.getIdentityHashCode());
                }
                // With the shared monitor this is reentrant, not the second edge of a deadlock.
                assertFalse(AuthorizedMechanicalEvidenceRegistry.verify("subclass","Circle of Stars",basis));
            }
            worker.join(3000);
            assertFalse("Registration remained blocked",worker.isAlive());
            if(error.get()!=null)throw new AssertionError(error.get());
        } finally {
            worker.join(3000);
            if(!worker.isAlive())assertEquals(0,AuthorizedMechanicalEvidenceRegistry.restoreReplacing(before).optInt("blocked_records",-1));
        }
    }
}
