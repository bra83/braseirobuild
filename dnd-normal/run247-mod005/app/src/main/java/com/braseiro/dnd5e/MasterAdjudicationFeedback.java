package com.braseiro.dnd5e;
final class MasterAdjudicationFeedback {
    private MasterAdjudicationFeedback(){}
    static boolean isReview(String raw){
        String q=FictionTurnIntent.fold(raw);
        return q.matches(".*\\b(?:nao era pra|nao era para|era pra|era para|deveria ter|devia ter|por que nao|porque nao|por qual motivo nao)\\b.*\\b(?:teste|rolagem|rolar)\\b.*")
            ||q.matches(".*\\b(?:teste|rolagem)\\b.*\\b(?:cena anterior|nessa cena|nesta cena)\\b.*");
    }
}
