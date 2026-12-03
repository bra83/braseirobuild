package br.com.tutorclinico;
import java.util.*;
/** Source identities, not copyrighted contents. Names correspond to the authenticated v3 package. */
final class EcoPrivateLibraryCatalog {
    static final class Source {
        final String file,keys,authors,title;
        Source(String f,String k,String a,String t){file=f;keys=k;authors=a;title=t;}
        boolean matches(String key){return !key.isEmpty()&&Arrays.asList(keys.split("\\|")).contains(key);}
    }
    private static final Map<String,Source> BY_FILE=new LinkedHashMap<>();
    private static void add(String f,String k,String a,String t){BY_FILE.put(f,new Source(f,k,a,t));}
    static {
        add("Anna freud - O EGO E OS MECANISMOS DE DEFESA - completo.pdf","Anna Freud","Anna Freud","O ego e os mecanismos de defesa");
        add("Freud-Gesammelte-Werke-1.pdf","Freud","Sigmund Freud","Obras reunidas — volume 1");
        add("Freud-Gesammelte-Werke-2_3.pdf","Freud","Sigmund Freud","Obras reunidas — volume 2–3");
        add("Freud-Gesammelte-Werke-4.pdf","Freud","Sigmund Freud","Obras reunidas — volume 4");
        add("Freud-Gesammelte-Werke-5.pdf","Freud","Sigmund Freud","Obras reunidas — volume 5");
        add("Freud-Gesammelte-Werke-6.pdf","Freud","Sigmund Freud","Obras reunidas — volume 6");
        add("Freud-Gesammelte-Werke-7.pdf","Freud","Sigmund Freud","Obras reunidas — volume 7");
        add("Freud-Gesammelte-Werke-8.pdf","Freud","Sigmund Freud","Obras reunidas — volume 8");
        add("Freud-Gesammelte-Werke-9.pdf","Freud","Sigmund Freud","Obras reunidas — volume 9");
        add("Freud-Gesammelte-Werke-10.pdf","Freud","Sigmund Freud","Obras reunidas — volume 10");
        add("Freud-Gesammelte-Werke-11.pdf","Freud","Sigmund Freud","Obras reunidas — volume 11");
        add("Freud-Gesammelte-Werke-12.pdf","Freud","Sigmund Freud","Obras reunidas — volume 12");
        add("Freud-Gesammelte-Werke-13.pdf","Freud","Sigmund Freud","Obras reunidas — volume 13");
        add("Freud-Gesammelte-Werke-14.pdf","Freud","Sigmund Freud","Obras reunidas — volume 14");
        add("Freud-Gesammelte-Werke-15.pdf","Freud","Sigmund Freud","Obras reunidas — volume 15");
        add("Freud-Gesammelte-Werke-16.pdf","Freud","Sigmund Freud","Obras reunidas — volume 16");
        add("Freud-Gesammelte-Werke-17.pdf","Freud","Sigmund Freud","Obras reunidas — volume 17");
        add("Ferenczi, S. (1928). The elasticity of psychoanalytic technique.pdf","Ferenczi","Sándor Ferenczi","Elasticidade da técnica psicanalítica (1928)");
        add("Ferenczi-1916-Contribuicoes-a-psicanalise.pdf","Ferenczi","Sándor Ferenczi","Contribuições à psicanálise (edição inglesa de 1916)");
        add("Ferenczi-1933-Confusao-de-linguas.pdf","Ferenczi","Sándor Ferenczi","Confusão de línguas entre adultos e a criança (1933, tradução)");
        add("Klein-1935-Psicogenese.pdf","Klein","Melanie Klein","Contribuição à psicogênese dos estados maníaco-depressivos (1935)");
        add("Klein-1937-Amor-culpa-reparacao.pdf","Klein","Melanie Klein","Amor, culpa e reparação (1937)");
        add("Klein-1940-Luto.pdf","Klein","Melanie Klein","Luto (1940)");
        add("Klein-1946-Mecanismos-esquizoides.pdf","Klein","Melanie Klein","Notas sobre alguns mecanismos esquizoides (1946)");
        add("Klein-1957-Inveja-e-gratidao.pdf","Klein","Melanie Klein","Inveja e gratidão (1957)");
        add("Klein_Origins_Transference.pdf","Klein","Melanie Klein","As origens da transferência (1952)");
        add("Winnicott-1953-Objetos-transicionais.pdf","Winnicott","Donald W. Winnicott","Objetos e fenômenos transicionais (1953)");
        add("Winnicott-1958-Capacidade-Estar-So.pdf","Winnicott","Donald W. Winnicott","A capacidade de estar só (1958)");
        add("Winnicott-1958-Da-pediatria-a-psicanalise.pdf","Winnicott","Donald W. Winnicott","Da pediatria à psicanálise (coletânea)");
        add("Winnicott-1960-Verdadeiro-Falso-Self.pdf","Winnicott","Donald W. Winnicott","Distorção do ego em termos de verdadeiro e falso self (1960)");
        add("Winnicott-1971-Criatividade.pdf","Winnicott","Donald W. Winnicott","A criatividade (excerto de 1971)");
        add("Winnicott-D.-1960.-The-Theory-of-the-Parent-Infant-Relationship.-International-Journal-of-Psycho-Analysis.-411.-pp.585-595-1.pdf","Winnicott","Donald W. Winnicott","A teoria da relação pais-bebê (1960)");
        add("Bion-1959-Ataques-ao-vinculo.pdf","Bion","Wilfred Bion","Ataques ao vínculo (1959, republicação)");
        add("1953-07-08.pdf","Lacan","Jacques Lacan","O simbólico, o imaginário e o real (1953)");
        add("1958-07-10.pdf","Lacan","Jacques Lacan","A direção do tratamento e os princípios de seu poder (1958)");
        add("Lacan-1949-Estadio-do-espelho.pdf","Lacan","Jacques Lacan","O estádio do espelho (1949)");
        add("Lacan-1953-Funcao-e-campo-da-fala.pdf","Lacan","Jacques Lacan","Função e campo da fala e da linguagem em psicanálise (1953)");
        add("Lacan-1957-Instancia-da-letra.pdf","Lacan","Jacques Lacan","A instância da letra no inconsciente (1957, tradução)");
        add("Lacan-Seminarios-1953-1957-ALI.pdf","Lacan","Jacques Lacan","Seminários 1953–1957 (coletânea francesa)");
        add("Lacan-Seminarios-1958-1963-ALI.pdf","Lacan","Jacques Lacan","Seminários 1958–1963 (coletânea francesa)");
        add("Lacan-Seminarios-1964-1967-ALI.pdf","Lacan","Jacques Lacan","Seminários 1964–1967 (coletânea francesa)");
        add("Green_Dead_Mother.pdf","André Green","André Green","A mãe morta (excerto)");
        add("Benjamin_Beyond_Doer_and_Done_to.pdf","Benjamin","Jessica Benjamin","Além de quem faz e de quem sofre a ação: a terceiridade (2004)");
        add("Benjamin_Master_and_Slave.pdf","Benjamin","Jessica Benjamin","Os vínculos do amor — capítulo sobre senhor e escravo (excerto)");
        add("Bromberg-1996-Standing-in-the-Spaces.pdf","Bromberg","Philip Bromberg","Entre os espaços: multiplicidade do self e relação psicanalítica (artigo de 1996)");
        add("Bromberg_Introduction.pdf","Bromberg","Philip Bromberg","Entre os espaços — introdução (excerto)");
        add("Bromberg_Standing.pdf","Bromberg","Philip Bromberg","Entre os espaços — excerto");
        add("Bowlby-1958-Vinculo-com-a-mae.pdf","Bowlby","John Bowlby","A natureza do vínculo da criança com a mãe (1958)");
        add("Bowlby-1960-Angustia-de-separacao.pdf","Bowlby","John Bowlby","Angústia de separação (1960)");
        add("Bowlby-1960-Luto-na-infancia.pdf","Bowlby","John Bowlby","Luto na infância (1960)");
        add("attachmentlossvo00john.pdf","Bowlby","John Bowlby","Apego e perda — volume 1: Apego");
        add("Fonagy-2019-Confianca-epistemica.pdf","Fonagy|Luyten","Fonagy, Luyten, Allison e Campbell","Mentalização, confiança epistêmica e fenomenologia da psicoterapia (2019)");
        add("Fonagy_MBT chapter for Kaplan and Sadock complete 071015.pdf","Fonagy|Bateman","Bateman e Fonagy","Tratamento baseado em mentalização — capítulo de Kaplan e Sadock");
        add("Fonagy_aARCP_Mentalizing_approach_to_psychopathology_FINAL_accepted.pdf","Fonagy|Luyten","Luyten, Campbell, Allison e Fonagy","Abordagem da psicopatologia pela mentalização (2020)");
        add("Luyten-2024-Mentalizacao.pdf","Fonagy|Luyten","Luyten, Campbell, Moser e Fonagy","Papel da mentalização nas intervenções psicológicas em adultos (revisão sistemática, 2024)");
        add("Luyten_Mentalizing Individuals, Families and Systems_VoR.pdf","Fonagy|Bateman|Luyten","Luyten, Malcorps, Bateman e Fonagy","Mentalização de indivíduos, famílias e sistemas (2024)");
        add("Reflective Functioning Manual v5 1998.pdf","Fonagy","Fonagy, Target, H. Steele e M. Steele","Manual de função reflexiva, versão 5 (1998)");
        add("journal.pone.0158678.PDF","Fonagy|Luyten","Fonagy, Luyten e colaboradores","Desenvolvimento e validação inicial do Questionário de Função Reflexiva (2016)");
        add("McWilliams_Psychoanalytic_Character_Diagnosis.pdf","McWilliams","Nancy McWilliams","Diagnóstico psicanalítico — excerto da edição de 1994");
        add("Lingiardi_Psychodynamic_diagnostic_manual_2025.pdf","Lingiardi|McWilliams","Lingiardi e McWilliams","Apresentação do PDM-3 (artigo de 2025, não o manual)");
        add("Solms-2013-Id-Consciente.pdf","Solms","Mark Solms","O id consciente (2013)");
        add("Solms_2018_Neurobiological_Underpinnings.pdf","Solms","Mark Solms","Fundamentos neurobiológicos da teoria e terapia psicanalíticas (2018)");
        add("Solms_2019_Hard_Problem_Consciousness.pdf","Solms","Mark Solms","O problema difícil da consciência e o princípio da energia livre (2019)");
        add("Shedler-2010-Eficacia.pdf","Shedler","Jonathan Shedler","A eficácia da psicoterapia psicodinâmica (2010)");
        add("Jung-1916-Psicologia-do-inconsciente.pdf","Jung","Carl Gustav Jung","Psicologia do inconsciente (tradução inglesa de 1916)");
        add("Jung-1916-Textos-de-psicologia-analitica.pdf","Jung","Carl Gustav Jung","Textos reunidos de psicologia analítica (edição inglesa de 1916)");
        add("Jung_CollectiveUnconscious.pdf","Jung","Carl Gustav Jung","O conceito de inconsciente coletivo");
        add("Jung_MotherArchetype.pdf","Jung","Carl Gustav Jung","Aspectos psicológicos do arquétipo materno");
        add("Apego-e-organizacao-da-personalidade-2019.pdf","","Fuchshuber e colaboradores","Apego, organização da personalidade e funcionamento emocional após trauma infantil (2019)");
        add("CID11-perspectiva-psicodinamica-2021.pdf","","Blüml e Doering","Transtornos da personalidade na CID-11: perspectiva psicodinâmica (2021)");
        add("Defesas-e-narcisismo-2021.pdf","","Kampe e colaboradores","Mecanismos de defesa no narcisismo grandioso e vulnerável (2021)");
        add("Duschinsky-Foster-2021-Mentalizacao-e-confianca-epistemica.pdf","","Duschinsky e Foster","Mentalização e confiança epistêmica (2021)");
        add("EEG-entrevista-estrutural-2022.pdf","","Buchheim, Kernberg e colaboradores","EEG e técnicas de intervenção na entrevista estrutural (estudo de caso, publicado em 2023)");
        add("Relacoes-objetais-neurociencia-2021.pdf","","Svrakic e Zorumski","Neurociência das relações objetais: proposta de modelo integrativo (2021)");
        add("Validade-gravidade-personalidade-2021.pdf","","Nazari e colaboradores","Validade da gravidade do funcionamento da personalidade (2021)");
        add("Xie_Yan_Peng_2023_Winnicott.pdf","","Xie, Yan e Peng","Revisão das concepções de tratamento de Winnicott (2023)");
    }
    static Source source(String file){return BY_FILE.get(file);}
    static List<String> filesFor(String author){
        List<String> out=new ArrayList<>();
        for(Source s:BY_FILE.values())if(s.matches(author))out.add(s.file);
        return out;
    }
}
