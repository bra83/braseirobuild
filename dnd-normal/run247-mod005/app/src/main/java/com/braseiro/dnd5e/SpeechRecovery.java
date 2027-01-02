package com.braseiro.dnd5e;

final class SpeechRecovery {
    private SpeechRecovery(){}
    static String cause(String reason){
        String r=reason==null?"":reason.toLowerCase(java.util.Locale.ROOT);
        if(r.contains("limite local"))return "Limite local de voz atingido";
        if(r.contains("429")||r.contains("quota")||r.contains("limite e está"))return "Limite do serviço de voz atingido";
        if(r.contains("503")||r.contains("high demand"))return "Serviço de voz sobrecarregado";
        if(r.contains("401")||r.contains("403")||r.contains("autorização"))return "Acesso à voz não autorizado";
        if(r.contains("timeout")||r.contains("timed out"))return "Tempo de espera da voz esgotado";
        return "Não foi possível gerar o próximo trecho de voz";
    }
    static boolean drainFirst(int index,boolean playbackStarted){
        return index>0||playbackStarted;
    }
    static String rest(java.util.List<String> queue,int index){
        StringBuilder b=new StringBuilder();
        for(int i=Math.max(0,index);i<queue.size();i++){
            if(b.length()>0)b.append(' ');
            b.append(queue.get(i));
        }
        return b.toString().trim();
    }
}