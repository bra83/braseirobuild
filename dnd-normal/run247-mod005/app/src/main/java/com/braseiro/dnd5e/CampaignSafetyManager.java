package com.braseiro.dnd5e;

import android.content.Context;
import android.util.AtomicFile;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Date;
import java.util.Locale;

/**
 * Camada de segurança da campanha.
 *
 * Os snapshots são escritos de forma atômica, possuem SHA-256, são validados
 * antes da restauração e nunca interpretam uma falha de leitura como campanha
 * vazia. Somente as cinco versões válidas mais recentes são mantidas.
 */
public final class CampaignSafetyManager {
    private static final int MAX_SNAPSHOTS = 5;
    private final Context context;
    private final AppDb db;
    private final File snapshotsDir;
    private final File diagnosticsFile;
    private String startupMessage = "Banco ainda não verificado.";

    public CampaignSafetyManager(Context context, AppDb db) {
        this.context = context.getApplicationContext();
        this.db = db;
        this.snapshotsDir = new File(this.context.getFilesDir(), "campaign_snapshots");
        this.diagnosticsFile = new File(this.context.getFilesDir(), "braseiro_diagnostics.log");
        if (!snapshotsDir.exists()) snapshotsDir.mkdirs();
    }

    public synchronized String startupCheck() {
        try {
            db.repairSceneKeys();
            JSONObject health = db.healthCheck();
            if (!health.optBoolean("healthy")) {
                appendDiagnostic("Banco reprovado na inicialização: " + health);
                // Never import a potentially stale snapshot just because a
                // startup integrity/ledger probe failed. Such a restore can
                // silently erase the user's newer scene, heroes and journal,
                // particularly while other startup workers are initializing.
                // The explicit restoreLatest()/restoreSnapshot() paths remain
                // available after the user has reviewed the diagnostic.
                startupMessage = snapshotFileCount()==0
                    ? "Banco com inconsistência; os dados foram preservados. Nenhum snapshot válido está disponível. Exporte o diagnóstico antes de qualquer alteração."
                    : "Banco com inconsistência; seus dados não foram sobrescritos. Há um snapshot para restauração MANUAL, mediante confirmação. Exporte o diagnóstico primeiro.";
                return startupMessage;
            }
            if (snapshotFiles().length == 0)
                startupMessage = "Banco íntegro • primeiro snapshot será criado em segundo plano.";
            else
                startupMessage = "Banco íntegro • snapshots automáticos ativos.";
        } catch (Exception e) {
            startupMessage = "A verificação de segurança falhou: " + safe(e);
            appendDiagnostic(startupMessage);
        }
        return startupMessage;
    }

    public String getStartupMessage() { return startupMessage; }

    /**
     * Cria o primeiro snapshot fora da inicialização da interface. O método é
     * idempotente: duas solicitações simultâneas nunca publicam dois snapshots.
     */
    public synchronized File ensureInitialSnapshot() throws Exception {
        if (snapshotFiles().length > 0) return null;
        return createSnapshot("Primeiro snapshot íntegro");
    }

    /** Contagem barata; não abre nem desserializa os snapshots. */
    public synchronized int snapshotFileCount() { return snapshotFiles().length; }

    public synchronized File beforeDestructiveChange(String reason) throws Exception {
        File snapshot = createSnapshot("Antes de: " + reason);
        db.addAuditEvent("segurança", "Snapshot preventivo", reason, "{}", "{}", false);
        return snapshot;
    }

    public synchronized File createSnapshot(String reason) throws Exception {/*BR_JSON_WRAP*/try{

        String stamp = new SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(new Date());
        String world = "mystara".equals(db.getActiveMapProfile()) ? "mystara" : "dnd";
        File target = new File(snapshotsDir, "snapshot_" + world + "_" + stamp + ".json");
        db.writeCampaignSnapshot(target,reason,null,0L);
        rememberVerified(target);
        prune();
        return target;
    }catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}

    // Journal checkpoints live separately from the five rotating safety
    // snapshots. They never delete or overwrite the user's normal backups.
    private File journalDir(){return new File(context.getFilesDir(),"journal_checkpoints");}
    private File journalFile(JSONObject entry){return new File(journalDir(),"scene_"+activeWorld()+"_"+JournalSceneCheckpoint.identity(entry)+".json");}
    private File journalReturn(){return new File(journalDir(),"return_"+activeWorld()+".json");}

    private void writeJournalBackup(File target,JSONObject backup,String reason)throws Exception{
        validateBackup(backup);
        CampaignSnapshotStream.save(target,backup,reason);
    }

    /** Call on a worker only; skip if a newer scene has already been saved. */
    public synchronized void captureJournalScene(long expectedRevision)throws Exception{
        if(!"dnd".equals(activeWorld()))return;
        JSONObject story=db.getStoryState();
        if(expectedRevision<=0||story.optLong("updated_at")!=expectedRevision)return;
        JSONObject entry=JournalSceneCheckpoint.currentEntry(story,db.queryList("SELECT * FROM journal WHERE world_profile=? AND kind='Cena' COLLATE NOCASE AND instr(body,?)>0 ORDER BY created_at DESC LIMIT 4",new String[]{activeWorld(),story.optString("last_narration","")}));
        if(entry.length()==0)return;
        File dest=journalFile(entry);
        if(dest.isFile())return;
        db.writeCampaignSnapshot(dest,"Cena do Diário",entry,expectedRevision);
        if(!dest.isFile())return;
        File[] points=journalDir().listFiles((dir,name)->name.startsWith("scene_dnd_")&&name.endsWith(".json"));
        if(points!=null){
            Arrays.sort(points,(a,b)->Long.compare(b.lastModified(),a.lastModified()));
            long bytes=0;
            for(int i=0;i<points.length;i++){
                bytes+=points[i].length();
                if(i>=20||bytes>256L*1024L*1024L){if(!points[i].equals(dest))points[i].delete();}
            }
        }
    }

    public boolean hasJournalReturn(){return journalReturn().isFile();}

    private JSONObject findJournalBackup(JSONObject entry)throws Exception{
        File exact=journalFile(entry);
        if(exact.isFile()){
            JSONObject backup=readAndValidate(exact).getJSONObject("backup");
            if(JournalSceneCheckpoint.matches(backup,entry))return backup;
        }
        // Older scenes may be recoverable from a pre-existing safety snapshot.
        // A text match alone is insufficient: require the exact journal record.
        for(File file:snapshotFiles())try{
            JSONObject backup=readAndValidate(file).getJSONObject("backup");
            if(JournalSceneCheckpoint.matches(backup,entry))return backup;
        }catch(Exception ignored){}
        throw new Exception("Esta cena não possui um ponto de restauração íntegro correspondente. O Diário antigo guardava somente o texto.");
    }

    public synchronized void restoreJournalScene(JSONObject entry)throws Exception{
        if(!"dnd".equals(activeWorld()))throw new Exception("Disponível apenas em D&D Normal.");
        restoreJournalBackup(findJournalBackup(entry));
    }

    public synchronized void restoreJournalReturn()throws Exception{
        restoreJournalBackup(readAndValidate(journalReturn()).getJSONObject("backup"));
    }

    private void restoreJournalBackup(JSONObject target)throws Exception{
        validateBackup(target);
        if(!activeWorld().equals(target.optString("worldProfile")))throw new Exception("Ponto pertence a outro mundo.");
        final JSONObject[] current={null};
        db.runInTransactionChecked(()->current[0]=db.exportAll());
        // Preserve the current branch even if the restore fails or the app dies.
        File rescue=journalReturn();
        writeJournalBackup(rescue,current[0],"Antes de voltar pelo Diário");
        try{
            db.importAll(target);
            if(!db.healthCheck().optBoolean("healthy",false))throw new Exception("Integridade do ponto restaurado não confirmada.");
        }catch(Exception failure){
            try{restore(rescue);}catch(Exception rollback){failure.addSuppressed(rollback);}
            throw failure;
        }
    }

    public synchronized String restoreLatest() throws Exception {
        File latest = latestValidSnapshot();
        if (latest == null) throw new Exception("Nenhum snapshot válido foi encontrado.");
        restore(latest);
        db.addAuditEvent("segurança", "Snapshot restaurado", latest.getName(), "{}", "{}", false);
        return latest.getName();
    }

    public synchronized String restoreSnapshot(String fileName) throws Exception {
        String safeName = fileName == null ? "" : new File(fileName).getName();
        if (safeName.length() == 0 || !safeName.equals(fileName)) throw new Exception("Nome de snapshot inválido.");
        File target = new File(snapshotsDir, safeName);
        if (!target.isFile()) throw new Exception("O snapshot de reversão não está mais disponível.");
        restore(target);
        db.addAuditEvent("segurança", "Resolução do Mestre desfeita", safeName, "{}", "{}", false);
        return safeName;
    }

    private void restore(File file) throws Exception {
        JSONObject envelope = readAndValidate(file);
        JSONObject backup = envelope.getJSONObject("backup");
        validateBackup(backup);
        String backupWorld="mystara".equals(backup.optString("worldProfile"))?"mystara":"dnd";if(!activeWorld().equals(backupWorld))throw new Exception("O snapshot pertence ao mundo "+backupWorld+"; selecione esse mundo antes de restaurar.");
        db.importAll(backup);
        JSONObject health=db.healthCheck();
        if(!health.optBoolean("healthy",false))throw new Exception("O snapshot foi lido, mas a verificação do banco restaurado falhou: "+health.optString("error",health.optString("quick_check","estado desconhecido")));
    }

    public synchronized JSONArray listSnapshots() {/*BR_JSON_WRAP*/try{
        JSONArray result = new JSONArray();
        File[] files = snapshotFiles();
        for (File file : files) {
            try {
                JSONObject env = readAndValidate(file);
                result.put(new JSONObject()
                        .put("name", file.getName())
                        .put("created_at", env.optLong("created_at", file.lastModified()))
                        .put("reason", env.optString("reason"))
                        .put("size_bytes", file.length())
                        .put("valid", true));
            } catch (Exception e) {
                try {
                    result.put(new JSONObject()
                            .put("name", file.getName())
                            .put("size_bytes", file.length())
                            .put("valid", false)
                            .put("error", safe(e)));
                } catch(Exception ignored){AppLog.ignored("CampaignSafetyManager","Falha tolerada; a execução continuou.",ignored);}
            }
        }
        return result;
    }catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}

    public synchronized JSONObject diagnosticReport() {/*BR_JSON_WRAP*/try{
        JSONObject out = new JSONObject();
        try {
            out.put("format", "braseiro-diagnostic");
            out.put("app_version", BuildConfig.VERSION_NAME);
            out.put("created_at", System.currentTimeMillis());
            out.put("database", db.healthCheck());
            out.put("snapshots", listSnapshots());
            out.put("audit_count", db.countAuditEvents());
            out.put("campaign", db.getCampaign());
            out.put("character_count", db.listCharacters().size());
            out.put("manual_count", db.countManuals());
            out.put("last_database_error", db.getLastDatabaseError());
            out.put("device", android.os.Build.MANUFACTURER + " " + android.os.Build.MODEL);
            out.put("android_api", android.os.Build.VERSION.SDK_INT);
            out.put("runtime_log_bytes", AppLog.bytes());
            out.put("runtime_log_tail", AppLog.tail(24000));
        } catch (Exception e) {
            try { out.put("diagnostic_error", safe(e)); } catch(Exception ignored){AppLog.ignored("CampaignSafetyManager","Falha tolerada; a execução continuou.",ignored);}
        }
        return out;
    }catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}

    public synchronized File writeDiagnosticReport() throws Exception {
        File dir = new File(context.getFilesDir(), "diagnostics");
        if (!dir.exists()) dir.mkdirs();
        File file = new File(dir, "Braseiro_diagnostico_" +
                new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(new Date()) + ".json");
        atomicWrite(file, diagnosticReport().toString(2));
        return file;
    }

    private JSONObject readAndValidate(File file) throws Exception {/*BR_JSON_WRAP*/try{
        JSONObject env=CampaignSnapshotStream.read(file);
        if(!"braseiro-safe-snapshot".equals(env.optString("format")))throw new Exception("Formato de snapshot incompatível.");
        JSONObject backup=env.optJSONObject("backup");
        int version=env.optInt("format_version",1);
        if(version==2){
            if(backup==null||!backup.has(Backup21IntegrityEnvelope.KEY)
                ||!CampaignSnapshotStream.digest(backup,false).equals(env.optString("payload_sha256")))
                throw new Exception("Checksum do snapshot não confere.");
        }else if(version==1){
            String payload=env.optString("payload","");
            if(payload.isEmpty()&&backup!=null)payload=backup.toString();
            if(payload.isEmpty()||!sha256(payload.getBytes("UTF-8")).equals(env.optString("payload_sha256")))
                throw new Exception("Checksum do snapshot não confere.");
            env.remove("payload");
            backup=new JSONObject(payload);
            env.put("backup",backup);
        }else throw new Exception("Versão do snapshot incompatível.");
        validateBackup(backup);
        return env;
    }catch(RuntimeException e){throw e;}catch(Exception e){throw new IllegalStateException(e);}}

    private void validateBackup(JSONObject backup) throws Exception {
        BackupContractValidator.requireValid(backup);
    }

    private File latestValidSnapshot() {
        for (File file : snapshotFiles()) {
            try { JSONObject envelope=readAndValidate(file);if(activeWorld().equals(envelope.getJSONObject("backup").optString("worldProfile",activeWorld())))return file; }
            catch (Exception e) { appendDiagnostic("Snapshot inválido " + file.getName() + ": " + safe(e)); }
        }
        return null;
    }

    /** Retorna apenas snapshots do mundo ativo; snapshots legados são classificados pelo conteúdo. */
    private File[] snapshotFiles() {
        File[] all = allSnapshotFiles();java.util.ArrayList<File> selected=new java.util.ArrayList<File>();String world=activeWorld();
        for(File file:all){String name=file.getName();if(name.startsWith("snapshot_dnd_")||name.startsWith("snapshot_mystara_")){if(name.startsWith("snapshot_"+world+"_"))selected.add(file);continue;}try{JSONObject env=readAndValidate(file);if(world.equals(env.getJSONObject("backup").optString("worldProfile",world)))selected.add(file);}catch(Exception e){appendDiagnostic("Snapshot legado inválido "+name+": "+safe(e));}}
        return selected.toArray(new File[selected.size()]);
    }

    private File[] allSnapshotFiles() {
        File[] files = snapshotsDir.listFiles(new java.io.FileFilter() {
            public boolean accept(File file) {
                String name=file==null?"":file.getName();
                return file!=null&&file.isFile()&&name.startsWith("snapshot_")&&name.endsWith(".json");
            }
        });
        if (files == null) return new File[0];
        Arrays.sort(files, new Comparator<File>() {
            public int compare(File a, File b) { return Long.compare(b.lastModified(), a.lastModified()); }
        });
        return files;
    }

    private String activeWorld(){
        String value=context.getSharedPreferences("settings",Context.MODE_PRIVATE).getString("world_profile","");
        if(value==null||value.trim().length()==0)try{value=db.getActiveMapProfile();}catch(Exception error){AppLog.w("CampaignSafety","Não foi possível consultar o mundo ativo no banco; usando D&D.",error);value="dnd";}
        return "mystara".equals(value)?"mystara":"dnd";
    }

    private final java.util.Map<String,byte[]> verifiedFiles=new java.util.HashMap<>();
    private void rememberVerified(File file)throws Exception{
        byte[] digest=CampaignSnapshotStream.diskDigest(file);
        verifiedFiles.put(file.getAbsolutePath(),digest);
        context.getSharedPreferences("snapshot_verified_v1",0).edit()
            .putString(file.getName(),android.util.Base64.encodeToString(digest,android.util.Base64.NO_WRAP)).apply();
    }
    private void prune() {
        File[] files = snapshotFiles();
        if(files.length<=MAX_SNAPSHOTS)return;
        int valid=0;
        for(File file:files){
            try{
                String key=file.getAbsolutePath();
                byte[] previous=verifiedFiles.get(key);
                android.content.SharedPreferences seals=context.getSharedPreferences("snapshot_verified_v1",0);
                if(previous==null&&seals.contains(file.getName()))previous=android.util.Base64.decode(seals.getString(file.getName(),""),android.util.Base64.NO_WRAP);
                if(previous==null||!MessageDigest.isEqual(previous,CampaignSnapshotStream.diskDigest(file))){
                    // Never deserialize an unverified large legacy backup just to rotate files.
                    if(file.length()>4194304L)continue;
                    readAndValidate(file);
                    rememberVerified(file);
                }
                if(++valid>MAX_SNAPSHOTS&&file.delete()){verifiedFiles.remove(key);seals.edit().remove(file.getName()).apply();}
            }catch(Exception e){
                // Keep originals when validation could not complete, including temporary storage errors.
                appendDiagnostic("Snapshot mantido para revisão: "+file.getName()+": "+safe(e));
            }
        }
    }

    private void atomicWrite(File target, String text) throws Exception {
        File parent = target.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) throw new Exception("Não foi possível criar a pasta de segurança.");
        AtomicFile atomic = new AtomicFile(target);
        FileOutputStream out = null;
        try {
            out = atomic.startWrite();
            out.write(text.getBytes("UTF-8"));
            out.flush();
            out.getFD().sync();
            atomic.finishWrite(out);
        } catch (Exception e) {
            if (out != null) atomic.failWrite(out);
            throw e;
        }
    }

    private void appendDiagnostic(String message) {
        AppLog.w("CampaignSafety", message);
        try {
            FileOutputStream out = new FileOutputStream(diagnosticsFile, true);
            out.write((new Date() + " • " + message + "\n").getBytes("UTF-8"));
            out.flush();
            out.close();
        } catch (Exception e) { AppLog.w("CampaignSafety", "Falha ao gravar o diagnóstico local.", e); }
    }

    private static String read(File file) throws Exception {
        BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), "UTF-8"));
        StringBuilder b = new StringBuilder();
        char[] buffer = new char[8192];
        int n;
        while ((n = reader.read(buffer)) > 0) b.append(buffer, 0, n);
        reader.close();
        return b.toString();
    }

    private static String sha256(byte[] bytes) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
        StringBuilder b = new StringBuilder();
        for (byte value : digest) b.append(String.format(Locale.US, "%02x", value & 0xff));
        return b.toString();
    }

    private static String safe(Exception e) {
        return e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
    }
}
