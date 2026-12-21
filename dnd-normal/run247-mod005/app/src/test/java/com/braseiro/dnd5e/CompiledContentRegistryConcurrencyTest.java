package com.braseiro.dnd5e;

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
        CountDownLatch evidenceMonitorFree=new CountDownLatch(1);
        Thread probe=new Thread(() -> {
            synchronized(AuthorizedMechanicalEvidenceRegistry.class) { evidenceMonitorFree.countDown(); }
        },"evidence-monitor-probe");
        probe.setDaemon(true);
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
                // The historical lock inversion held the evidence class monitor
                // while waiting for mechanics. Probe the monitor from another
                // thread, without java.lang.management (not on Android's compile path).
                probe.start();
                assertTrue("Evidence registration must not hold its separate monitor while waiting for mechanics",
                    evidenceMonitorFree.await(2,TimeUnit.SECONDS));
                // With the shared monitor this is reentrant, not the second edge of a deadlock.
                assertFalse(AuthorizedMechanicalEvidenceRegistry.verify("subclass","Circle of Stars",basis));
            }
            worker.join(3000);
            assertFalse("Registration remained blocked",worker.isAlive());
            if(error.get()!=null)throw new AssertionError(error.get());
        } finally {
            worker.join(3000);
            probe.join(3000);
            if(!worker.isAlive())assertEquals(0,AuthorizedMechanicalEvidenceRegistry.restoreReplacing(before).optInt("blocked_records",-1));
        }
    }
}
