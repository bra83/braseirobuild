package br.com.tutorclinico

import android.content.Context
import com.k2fsa.sherpa.onnx.*
import java.io.File

/** TAGARELA PT-BR fine-tune, INT8 sherpa-onnx TDT export; no network. Caches recognizer to avoid repeated initialization. */
internal class TagarelaEngine(context: Context, private val mode:String): AutoCloseable {
    data class Span(val text:String,val start:Long,val end:Long)
    private val recognizer: OfflineRecognizer?
    private val online: OnlineRecognizer?
    private val whitespace = Regex("\\s+")

    companion object {
        @Volatile private var cachedInstance: TagarelaEngine? = null
        private var leases = 0
        private var releasePending = false

        @Synchronized
        fun getOrCreate(context: Context, mode:String): TagarelaEngine {
            if(cachedInstance?.mode!=mode && cachedInstance!=null){check(leases==0);releaseCached()}
            val engine = cachedInstance ?: TagarelaEngine(context.applicationContext,mode).also { cachedInstance = it }
            leases++
            return engine
        }

        @Synchronized
        fun releaseLease(engine: TagarelaEngine) {
            check(cachedInstance === engine && leases > 0) { "Invalid TAGARELA lease" }
            leases--
            if (leases == 0 && releasePending) releaseCached()
        }

        @Synchronized
        fun releaseCached() {
            if (leases > 0) { releasePending = true; return }
            cachedInstance?.close()
            cachedInstance = null
            releasePending = false
        }
    }

    init {
        val root=if(mode=="tagarela") File(context.noBackupFilesDir,"tagarela-bf31b61") else EcoOptionalAsr.verified(context,mode)
        if(!root.exists()&&!root.mkdirs())error("Não foi possível preparar TAGARELA")
        if(mode=="tagarela") for(name in listOf("encoder.int8.onnx","decoder.int8.onnx","joiner.int8.onnx","tokens.txt")){
            val file=File(root,name)
            val asset="tagarela/$name"
            val size=context.assets.openFd(asset).use { it.length }
            if(!file.isFile||file.length()!=size){
                val tmp=File(root,name+".tmp")
                try{
                    context.assets.open(asset).use { input->tmp.outputStream().use { input.copyTo(it, 256 * 1024) } }
                    check(tmp.length()==size){"Modelo TAGARELA incompleto"}
                    if(file.exists())check(file.delete())
                    check(tmp.renameTo(file))
                }finally{tmp.delete()}
            }
        }
        online=if(mode=="nemotron"||mode=="nemotron-ptbr") OnlineRecognizer(config=OnlineRecognizerConfig(
            featConfig=FeatureConfig(sampleRate=16000,featureDim=128),
            modelConfig=OnlineModelConfig(transducer=OnlineTransducerModelConfig(
                encoder=File(root,"encoder.int8.onnx").absolutePath, decoder=File(root,"decoder.int8.onnx").absolutePath, joiner=File(root,"joiner.int8.onnx").absolutePath),
                tokens=File(root,"tokens.txt").absolutePath,numThreads=4,debug=false,provider="cpu",modelType="nemotron"),
            enableEndpoint=false,decodingMethod="greedy_search")) else null
        recognizer=if(mode=="turbo") OfflineRecognizer(config=OfflineRecognizerConfig(
            featConfig=FeatureConfig(sampleRate=16000,featureDim=128),
            modelConfig=OfflineModelConfig(whisper=OfflineWhisperModelConfig(
                encoder=File(root,"turbo-encoder.int8.onnx").absolutePath,
                decoder=File(root,"turbo-decoder.int8.onnx").absolutePath,
                language="pt",task="transcribe"),
                tokens=File(root,"turbo-tokens.txt").absolutePath,numThreads=4,debug=false,provider="cpu"),
            decodingMethod="greedy_search")) else if(online==null) OfflineRecognizer(config=OfflineRecognizerConfig(
            featConfig=FeatureConfig(sampleRate=16000,featureDim=128),
            modelConfig=OfflineModelConfig(
                transducer=OfflineTransducerModelConfig(
                    encoder=File(root,"encoder.int8.onnx").absolutePath,
                    decoder=File(root,"decoder.int8.onnx").absolutePath,
                    joiner=File(root,"joiner.int8.onnx").absolutePath),
                tokens=File(root,"tokens.txt").absolutePath,modelType="nemo_transducer",numThreads=4,debug=false,provider="cpu"),
            decodingMethod="greedy_search")) else null
    }
    @Synchronized
    fun decode(pcm:ByteArray):List<Span>{
        val audio=FloatArray(pcm.size/2){i->((pcm[2*i].toInt() and 255) or (pcm[2*i+1].toInt() shl 8)).toShort()/32768f}
        val onlineEngine=online
        val result=if(onlineEngine!=null){
            val stream=onlineEngine.createStream()
            try{
                stream.setOption("language","pt-BR")
                for(i in audio.indices step 16000){
                    stream.acceptWaveform(audio.copyOfRange(i,minOf(i+16000,audio.size)),16000)
                    while(onlineEngine.isReady(stream))onlineEngine.decode(stream)
                }
                stream.acceptWaveform(FloatArray(16000),16000);stream.inputFinished()
                while(onlineEngine.isReady(stream))onlineEngine.decode(stream)
                val r=onlineEngine.getResult(stream)
                Triple(r.text,r.tokens,r.timestamps)
            }finally{stream.release()}
        }else{
            val engine=requireNotNull(recognizer);val stream=engine.createStream()
            try{stream.acceptWaveform(audio,16000);engine.decode(stream);val r=engine.getResult(stream);Triple(r.text,r.tokens,r.timestamps)}
            finally{stream.release()}
        }
        try{
            val text=result.first.trim()
            if(text.isEmpty())return emptyList()
            val max=pcm.size/32L
            // Use native token timestamps only when token reconstruction matches the actual transcript.
            val tokens=result.second;val times=result.third
            fun clean(s:String)=s.replace('▁',' ').trim().replace(whitespace," ")
            if(tokens.isEmpty()||tokens.size!=times.size||times.any{!it.isFinite()||it<0}||
                clean(tokens.joinToString(""))!=clean(text)||(1 until times.size).any{times[it]<times[it-1]})
                return listOf(Span(text,0,max))
            val out=mutableListOf<Span>();var first=0
            fun emit(last:Int){
                val s=clean(buildString { for (j in first..last) append(tokens[j]) })
                val start=(times[first]*1000).toLong().coerceIn(0,max)
                val next=if(last+1<times.size)(times[last+1]*1000).toLong() else max
                val end=next.coerceIn(start,max)
                if(s.isNotEmpty())out.add(Span(s,start,end))
            }
            for(i in 1 until tokens.size){
                val boundary=tokens[i].startsWith("▁")||tokens[i].startsWith(" ")
                if(boundary&&(times[i]-times[i-1]>0.65f||times[i]-times[first]>7f||tokens[i-1].endsWith(".")||tokens[i-1].endsWith("?")||tokens[i-1].endsWith("!"))){emit(i-1);first=i}
            }
            emit(tokens.lastIndex)
            return if(out.isNotEmpty()&&clean(out.joinToString(" "){it.text})==clean(text))out else listOf(Span(text,0,max))
        }finally{audio.fill(0f)}
    }
    override fun close(){recognizer?.release();online?.release()}
}
