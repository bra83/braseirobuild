package com.braseiro.dnd5e;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.Arrays;
public class SpeechRecoveryTest {
    @Test public void queuedAudioIsKeptWhilePlayerIsPreparing(){
        assertFalse(SpeechRecovery.drainFirst(0,false));
        assertTrue(SpeechRecovery.drainFirst(1,false));
        assertTrue(SpeechRecovery.drainFirst(3,true));
        assertEquals("segunda terceira",SpeechRecovery.rest(Arrays.asList("primeira","segunda","terceira"),1));
    }
    @Test public void reasonIsClassifiedWithoutEchoingSecrets(){
        assertTrue(SpeechRecovery.cause("Limite local de Charon atingido.").contains("local"));
        assertTrue(SpeechRecovery.cause("HTTP 503").contains("sobrecarregado"));
        assertTrue(SpeechRecovery.cause("429").contains("Limite"));
        assertFalse(SpeechRecovery.cause("key=xyz").contains("xyz"));
    }
    @Test public void handoffAfterFirstClipSkipsCompletedAudio(){
        NarrationPlaybackStateMachine m=new NarrationPlaybackStateMachine();
        m.startSession(8,8,Arrays.asList("Um.","Dois.","Três."),true,NarrationPlaybackStateMachine.VoiceSource.CHARON);
        m.onChunkSynthesized(0,8);
        m.onChunkPlaybackStarted(0,8);
        m.onSynthesisFailed(1,8,"503",503,false);
        m.onChunkPlaybackCompleted(0,8);
        assertEquals("Dois. Três.",m.getUnheardRemainingText());
        m.onFallbackStarted(NarrationPlaybackStateMachine.VoiceSource.ANDROID_TTS,8);
        m.onChunkPlaybackCompleted(2,8);
        assertEquals("",m.getUnheardRemainingText());
    }
}