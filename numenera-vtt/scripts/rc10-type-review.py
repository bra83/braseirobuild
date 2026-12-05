#!/usr/bin/env python3
"""Revisão autoral das capacidades selecionáveis no Player's Guide (2013), pp. 18–33."""
from pathlib import Path
import json,re,sys,unicodedata
p=Path(sys.argv[1])/'rules-catalog.js';s=p.read_text();m=re.search(r' const TYPES=(\{.*?\});\n',s);T=json.loads(m.group(1))
def update(tipo,en,pt,tier,cost,stat,kind,range_,desc,page,effect='adjudication',value=0):
 old=next((a for a in T[tipo] if a['enName']==en),None)
 new={'id':tipo.lower()+'-'+re.sub('[^a-z0-9]+','-',unicodedata.normalize('NFD',pt).encode('ascii','ignore').decode().lower()).strip('-'),'name':pt,'enName':en,'tier':tier,'kind':kind,'costStat':stat,'costAmount':cost,'range':range_,'effectType':effect,'effectValue':value,'source':f'Guia do Jogador (2013), p. {page}','summary':desc}
 if old:
  new['id']=old['id'];old.update(new)
 else:T[tipo].append(new)
A='acao';F='facilitador';P='potencia';V='velocidade';I='intelecto';ME='imediata';SH='curta';LO='longa';PE='pessoal'
# Retain IDs, including corrected names and tiers. No new automatic effect is asserted.
G='Glaive'
for en,pt,t,c,st,k,r,d,pag in [
('Bash','Esmagar',1,1,P,A,ME,'Ataque corpo a corpo com 1 dano a menos; se acertar, deixa o alvo desorientado por uma rodada, dificultando suas tarefas em um passo.',18),
('Pierce','Trespassar',1,1,V,A,LO,'Ataque à distância que causa +1 dano com projétil de ponta afiada; use o alcance da arma.',18),
('Thrust','Estocada',1,1,P,A,ME,'Ataque corpo a corpo que causa +1 dano com gume ou ponta afiada.',18),
('No Need for Weapons','Sem Necessidade de Armas',1,0,None,F,ME,'Ataques desarmados contam como arma média, causando 4 de dano.',18),
('Trained Without Armor','Treinado sem Armadura',1,0,None,F,PE,'Treinamento nas defesas de Velocidade enquanto estiver sem armadura.',18),
('Chop','Retalhar',2,2,P,A,ME,'Ataque com arma cortante empunhada com duas mãos: penalidade de −1 no dado, +3 dano se acertar.',18),
('Crush','Esmagamento',2,2,P,A,ME,'Golpe contundente com duas mãos ou ambas as extremidades desarmadas: −1 no dado, +3 dano se acertar.',18),
('Reload','Recarregar',2,1,V,F,PE,'Recarrega e dispara, ou dispara e recarrega, na mesma ação.',18),
('Skill With Defense','Perícia com Defesa',2,0,None,F,PE,'Treine uma defesa de Potência, Velocidade ou Intelecto ainda não treinada. Pode escolher até três vezes, para defesas diferentes.',18),
('Successive Attack','Ataque Sucessivo',2,2,V,F,LO,'Ao derrotar um inimigo, ataque imediatamente outro ao alcance na mesma ação.',18),
('Experienced With Armor','Experiente com Armadura',3,0,None,F,PE,'A redução do desgaste de Potência por hora e da penalidade de Velocidade passa a 3.',19),
('Lunge','Investida',3,2,P,A,ME,'Golpe com extensão do corpo: dificuldade +1 passo; se acertar, +4 dano.',19),
('Slice','Fatiar',3,2,V,A,ME,'Ataque rápido com ponta ou lâmina: dificuldade −1 passo; se acertar, causa 1 dano a menos.',19),
('Spray','Rajada',3,2,V,A,LO,'Arma de disparo rápido: use 1d6+1 munições, ou todas as disponíveis se menos; dificuldade −1 passo, dano −1.',19),
('Trick Shot','Tiro de Truque',3,2,V,A,LO,'Atire em dois alvos próximos entre si; faça testes separados, cada um um passo mais difícil.',19),
('Capable Warrior','Guerreiro Capaz',4,0,None,F,PE,'Seus ataques causam +1 dano.',19),
('Experienced Defender','Defensor Experiente',4,0,None,F,PE,'Ao usar armadura, recebe +1 de Armadura.',20),
('Feint','Finta',4,2,V,A,ME,'Gaste uma ação distraindo o alvo. Na rodada seguinte, ataque corpo a corpo contra ele com dificuldade −1 passo e +4 dano se acertar.',20),
('Minor to Major','De Menor a Maior',4,0,None,F,PE,'Escolha ataques de Potência ou de Velocidade; um 19 natural nesses ataques também pode produzir efeito maior.',20),
('Snipe','Tiro de Precisão',4,2,V,A,LO,'Uma ação para mirar; na rodada seguinte faça ataque à distância com dificuldade −1 passo e +4 dano se acertar.',20),
('Arc Spray','Rajada em Arco',5,3,V,A,LO,'Arma de disparo rápido contra até três alvos adjacentes; testes separados com dificuldade +1 passo.',20),
('Jump Attack','Ataque em Salto',5,5,P,A,ME,'Teste de Potência dificuldade 4 para saltar e atacar; sucesso no salto concede +3 dano e derruba o alvo se o ataque acertar. Falha permite ataque comum.',20),
('Mastery With Armor','Maestria com Armadura',5,0,None,F,PE,'Elimina desgaste de Potência e redução de Velocidade por armadura; substitui Experiente com Armadura.',20),
('Mastery With Defense','Maestria com Defesa',5,0,None,F,PE,'Especializa uma defesa já treinada; pode escolher até três vezes, para defesas diferentes.',20),
('Parry','Aparar',5,5,V,F,PE,'Por dez rodadas, dificulte os ataques recebidos reduzindo em um passo seus testes de defesa de Velocidade.',20),
('Finishing Blow','Golpe Final',6,5,P,F,ME,'Se atingir inimigo caído, atordoado ou incapacitado, acrescente 6 de dano.',20),
('Slayer','Matador',6,3,P,F,ME,'Após acertar criatura de nível até 5, faça segundo teste com a mesma estatística; sucesso mata a criatura. Contra PJ, piora um estágio do marcador de dano.',20),
('Spin Attack','Ataque Giratório',6,5,V,A,ME,'Sem se deslocar, ataque até cinco inimigos ao alcance com testes separados; o limite de Esforço é compartilhado pela ação.',20),
('Weapon and Body','Arma e Corpo',6,5,V,A,ME,'Ataque de arma seguido de soco ou chute na mesma ação, com testes separados e limite total de Esforço.',20),
]:update(G,en,pt,t,c,st,k,r,d,pag, 'adjudication')
N='Nano'
for en,pt,t,c,st,k,r,d,pag in [
('Hedge Magic','Magia Limitada',1,1,I,A,SH,'Pequenas alterações de aparência, levitação de objetos pequenos, limpeza, reparo simples ou preparo de alimento existente. Não causa dano.',24),
('Onslaught','Massacre',1,1,I,A,SH,'Alvo visível em alcance curto. Força: 4 de dano físico; mente: 2 de Intelecto que ignora Armadura. Seres sem mente podem ser imunes.',24),
('Push','Empurrar',1,2,I,A,SH,'Empurre objeto ou criatura visível, até seu tamanho, solto e em alcance curto, uma distância imediata. Não permite manipulação fina.',24),
('Scan','Varredura',1,2,I,A,SH,'Analisa um pequeno volume em alcance curto; revela nível e propriedades observáveis da matéria e energia, sem explicar automaticamente a função.',24),
('Ward','Proteção',1,0,None,F,PE,'Campo permanente que concede +1 de Armadura.',24),
('Adaptation','Adaptação',2,2,I,A,PE,'Proteção ambiental por 28 horas. Custo de 2 a 10, definido pela gravidade; custo integral por alvo adicional. Não protege de ataques instantâneos.',24),
('Flash','Lampejo',2,4,I,A,SH,'Explosão em ponto visível de alcance curto; 2 de dano a todos na área imediata. Cada Esforço de dano dá +2 por alvo e garante 1 de dano aos que resistirem.',24),
('Hover','Flutuar',2,2,I,A,PE,'Levite por até dez minutos; uma ação controla posição ou deslocamento curto. Sem concentrar-se, deriva com vento e impulso.',24),
('Mind Reading','Ler Mentes',2,4,I,A,SH,'Leia pensamentos superficiais do alvo visível por até um minuto; sair do alcance encerra o contato.',24),
('Stasis','Estase',2,3,I,A,SH,'Imobilize alvo visível até seu tamanho em alcance curto por um minuto.',24),
('Barrier','Barreira',3,3,I,A,ME,'Barreira imóvel opaca de energia, 3 m por 3 m, nível 2, por dez minutos. Cada nível de Esforço pode elevar o nível da barreira em um.',25),
('Countermeasures','Contramedidas',3,4,I,A,ME,'Encerra efeito de numenera ao toque ou cancela esoterismo recebido como defesa; pode suprimir dispositivo por 1d6 rodadas.',25),
('Energy Protection','Proteção Energética',3,3,I,A,PE,'Escolha energia conhecida: +10 Armadura contra ela por dez minutos ou +1 por 28 horas. Cada Esforço pode proteger até dois alvos adicionais tocados.',25),
('Sensor','Sensor',3,4,I,A,ME,'Cria sensor invisível e imóvel em alcance imediato por 28 horas. Uma ação permite perceber pelo sensor, mesmo de longe, sem sentidos extraordinários.',25),
('Targeting Eye','Olho de Mira',3,0,None,F,PE,'Treinado em ataques físicos à distância de esoterismos ou dispositivos de numenera; não em ataques mentais ou armas comuns.',26),
('Invisibility','Invisibilidade',4,4,I,A,PE,'Por dez minutos, especialização em furtividade e defesa de Velocidade. Ação reveladora interrompe a invisibilidade; outra ação pode retomá-la no tempo restante.',26),
('Mind Control','Controle Mental',4,6,I,A,ME,'Controle criatura tocada de nível até 2 por dez minutos. Esforço pode aumentar nível máximo; mantenha contato sensorial. Alvo não recorda ações controladas.',26),
('Regeneration','Regeneração',4,6,I,A,ME,'Escolha Potência ou Velocidade do alvo: recupere até 6 pontos ou eleve a 12, sem superar máximo. Um ponto por rodada; mantenha contato.',26),
('Reshape','Remodelar',4,5,I,A,SH,'Altere forma de pequeno volume de matéria sem mudar sua composição. Mudanças complexas exigem pelo menos dez minutos e teste de fabricação.',26),
('Slay','Matar',4,6,I,A,ME,'Toque criatura de nível até 3 para matá-la; contra PJ, piora um estágio do marcador de dano. Não causa 10 de dano genérico.',26),
('Absorb Energy','Absorver Energia',5,7,I,A,ME,'Ao tocar fonte de energia, recupere 1d10 Intelecto; cifra é inutilizada, artefato testa esgotamento. Excesso exige defesa de Potência; falha causa 5 dano e perda de uma rodada. Pode cancelar esoterismo recebido.',26),
('Dust to Dust','Do Pó ao Pó',5,7,I,A,ME,'Desintegre objeto não vivo tocado, menor que você, de nível até seu grau. Não é ataque de dano genérico.',26),
('Knowing the Unknown','Conhecer o Desconhecido',5,6,I,A,PE,'Consulte a datasfera para uma resposta geral a uma pergunta. Dificuldade cresce com raridade; não prevê o futuro.',26),
('Teleportation','Teletransporte',5,6,I,A,PE,'Teleporte-se a local conhecido no mesmo mundo. Cada Esforço pode levar até três alvos adicionais tocados.',26),
('True Senses','Sentidos Verdadeiros',5,0,None,F,PE,'Enxerga até 15 m em escuridão total como luz fraca; reconhece ilusões, disfarces e imitações sensoriais.',27),
('Control Weather','Controlar Clima',6,10,I,A,LO,'Altere o clima local. Nos primeiros dez minutos, concentre-se para produzir fenômenos intensos até cerca de 305 m, causando 6 dano por rodada quando apropriado.',27),
('Move Mountains','Mover Montanhas',6,9,I,A,LO,'Desloque até cerca de 9 t de material por até 15 m, aplicando força dentro de 76 m; pode alterar grandes estruturas e terreno.',27),
('Traverse the Worlds','Atravessar Mundos',6,8,I,A,PE,'Viaje instantaneamente a outro mundo ou realidade cuja existência conhece; dificuldade definida pelo mestre. Esforço pode levar até três alvos adicionais tocados.',27),
('Usurp Cypher','Usurpar Cifra',6,0,None,A,PE,'Uma única vez, destrua cifra carregada de efeito não instantâneo e adquira seu efeito permanente. Não pode substituir depois.',27),
]:update(N,en,pt,t,c,st,k,r,d,pag,'attack_mind_or_force' if en=='Onslaught' else 'adjudication',4 if en=='Onslaught' else 0)
J='Jack'
for en,pt,t,c,st,k,r,d,pag in [
('Bash','Esmagar',1,1,P,A,ME,'Ataque contundente corpo a corpo com +1 dano; não funciona com as armas mais leves, como chicote ou faca pequena.',29),
('Hedge Magic','Magia Limitada',1,1,I,A,SH,'Pequenas alterações de aparência, levitação de objetos pequenos, limpeza, reparo ou preparo de alimento existente. Não causa dano.',29),
('Pierce','Trespassar',1,1,V,A,LO,'Ataque à distância com +1 dano quando a arma tem ponta afiada; use o alcance da arma.',30),
('Practiced in Armor','Prática em Armadura',1,0,None,F,PE,'Reduz em 2 o desgaste horário de Potência e a redução de Velocidade por armadura.',30),
('Skill With Defense','Perícia com Defesa',1,0,None,F,PE,'Treine defesa de Potência, Velocidade ou Intelecto ainda não treinada. Até três escolhas, para defesas diferentes.',30),
('Thrust','Estocada',1,1,P,A,ME,'Ataque corpo a corpo com +1 dano com arma de ponta ou gume afiado.',30),
('Trained Without Armor','Treinado sem Armadura',1,0,None,F,PE,'Treinado em defesa de Velocidade enquanto não usa armadura.',30),
('Brute Finesse','Força com Finesse',2,0,None,F,PE,'Em tarefa não combativa de Velocidade, pode pagar parte do Esforço com Potência.',30),
('Experienced Adventurer','Aventureiro Experiente',2,0,None,F,PE,'Após sucesso não combativo sem 19 ou 20 natural, pode pagar um Esforço da mesma Reserva para efeito menor, sem alterar dificuldade.',30),
('No Need for Weapons','Sem Necessidade de Armas',2,0,None,F,ME,'Ataque desarmado conta como arma média.',30),
('Push','Empurrar',2,2,I,A,SH,'Empurre alvo visível, até seu tamanho, solto e em alcance curto uma distância imediata. Sem manipulação fina.',30),
('Reload','Recarregar',2,1,V,F,PE,'Recarregue e dispare na mesma ação, em qualquer ordem.',30),
('Ward','Proteção',2,0,None,F,PE,'Campo permanente que concede +1 Armadura.',30),
('Enhancement','Melhoria',3,4,I,A,PE,'Por dez minutos, +1 na Margem de uma estatística escolhida; somente uma versão ativa por vez.',30),
('Hover','Flutuar',3,3,I,A,PE,'Levite por dez minutos; uma ação controla posição ou deslocamento curto. Sem concentração, deriva.',30),
('Mind Reading','Ler Mentes',3,4,I,A,SH,'Leia pensamentos superficiais de alvo visível por até um minuto; sair do alcance rompe contato.',30),
('Onslaught','Massacre',3,2,I,A,SH,'Alvo visível em alcance curto: 4 de dano físico por força ou 2 de Intelecto sem Armadura; seres sem mente podem ser imunes.',30),
('Skill With Attacks','Perícia com Ataques',3,0,None,F,PE,'Treine uma combinação de peso e tipo de ataque (contundente, cortante ou à distância) ainda não treinada.',30),
('Analytical Combat','Combate Analítico',4,0,None,F,PE,'Em combate, pode pagar parte do Esforço de Potência ou Velocidade com Intelecto.',31),
('Lunge','Investida',4,2,P,A,ME,'Golpe corpo a corpo: dificuldade +1 passo; +4 dano se acertar.',31),
('Slice','Fatiar',4,2,V,A,ME,'Ataque de ponta ou lâmina: dificuldade −1 passo, dano −1 se acertar.',31),
('Spray','Rajada',4,2,V,A,LO,'Arma de disparo rápido: consome 1d6+1 munições, limitada às disponíveis; dificuldade −1 passo e dano −1.',31),
('Transdimensional Weapon','Arma Transdimensional',4,3,I,A,ME,'Arma corpo a corpo tocada vibra entre dimensões por uma hora, com +1 dano e capacidade de atingir alvos fora de fase.',31),
('Feint','Finta',5,3,V,A,ME,'Uma ação de distração; na rodada seguinte, ataque corpo a corpo com dificuldade −1 passo e +4 dano se acertar.',32),
('Snipe','Tiro de Precisão',5,3,V,A,LO,'Uma ação mirando; na rodada seguinte, ataque à distância com dificuldade −1 passo e +4 dano se acertar.',32),
('Successive Attack','Ataque Sucessivo',5,2,V,F,LO,'Ao derrotar inimigo, ataque outro ao alcance imediatamente, na mesma ação.',32),
('Targeting Eye','Olho de Mira',5,0,None,F,PE,'Treine ataques físicos à distância de truques ou numenera, não mentais nem armas comuns.',32),
('Mastery With Defense','Maestria com Defesa',5,0,None,F,PE,'Especializa defesa já treinada; até três escolhas, para defesas diferentes.',32),
('Energy Protection','Proteção Energética',6,4,I,A,PE,'Contra energia conhecida, +10 Armadura por dez minutos ou +1 por 28 horas. Esforço pode proteger até dois alvos adicionais tocados.',32),
('Invisibility','Invisibilidade',6,5,I,A,PE,'Dez minutos com especialização em furtividade e defesa de Velocidade; ações reveladoras interrompem; uma ação retoma no tempo restante.',32),
('Parry','Aparar',6,6,V,F,PE,'Por dez rodadas, dificuldade de defesa de Velocidade reduzida em um passo.',33),
('Spin Attack','Ataque Giratório',6,6,V,A,ME,'Ataque até cinco inimigos ao alcance, sem deslocamento, com testes separados e limite total de Esforço.',33),
('True Senses','Sentidos Verdadeiros',6,0,None,F,PE,'Enxerga até 15 m em escuridão total como luz fraca e reconhece ilusões e imitações sensoriais.',33),
]:update(J,en,pt,t,c,st,k,r,d,pag,'attack_mind_or_force' if en=='Onslaught' else 'adjudication',4 if en=='Onslaught' else 0)
# Keep automatic tags for specific already-supported passive effects, not generic guesses.
for tipo in T:
 T[tipo].sort(key=lambda x:x['tier'])
 for a in T[tipo]:
  if a['enName']=='Ward':a.update(effectType='armor_bonus',effectValue=1)
  if a['enName']=='No Need for Weapons':a.update(effectType='unarmed_media',effectValue=4)
  if a['enName']=='Practiced in Armor':a.update(effectType='armor_training',effectValue=2)
  if a['enName']=='Experienced With Armor':a.update(effectType='armor_training',effectValue=3)
  if a['enName']=='Mastery With Armor':a.update(effectType='armor_training',effectValue=5)
  if a['enName']=='Trained Without Armor':a.update(effectType='defense_or_armor',effectValue=1)
  if a['enName']=='Reload':a.update(effectType='quick_reload',effectValue=1)
  # Some manually adjudicated offensive abilities still require a target.
  if a['enName'] in ['Bash','Pierce','Thrust','Chop','Crush','Lunge','Slice','Spray','Trick Shot','Feint','Snipe','Arc Spray','Jump Attack','Spin Attack','Weapon and Body','Flash','Slay']:a['effectType']='attack_manual'
s=s[:m.start(1)]+json.dumps(T,ensure_ascii=False,separators=(',',':'))+s[m.end(1):]
s=s.replace('Gastar 1 XP permite rolar novamente o d20 mantendo o melhor resultado (ou novo resultado).','Gastar 1 XP permite repetir um dado e manter o resultado mais favorável antes de consolidar as consequências.').replace('"Cap. 8, p. 89", "edition": "numenera-classico-2013", "formula": "Gastar 1 XP','"Livro básico (2013), pp. 18 e 110", "edition": "numenera-classico-2013", "formula": "Gastar 1 XP')
p.write_text(s)
print({k:len(v) for k,v in T.items()})
