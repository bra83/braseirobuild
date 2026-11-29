"""Metrics on actual app corpus with predeclared editorial targets, not clinical validation."""
import json,pathlib,math
import numpy as np
ROOT=pathlib.Path("build/eco-neural-audit")
def load():
    return json.loads((ROOT/"theory-corpus.json").read_text(encoding="utf-8"))
def save(name, data):
    ROOT.mkdir(parents=True,exist_ok=True)
    (ROOT/name).write_text(json.dumps(data,ensure_ascii=False,indent=2,allow_nan=False),encoding="utf-8")
def stats(results, key):
    ranks=[r[key] for r in results]
    return {"n":len(ranks),"recall_at_1":sum(r==1 for r in ranks)/len(ranks),"recall_at_5":sum(r is not None and r<=5 for r in ranks)/len(ranks),"recall_at_20":sum(r is not None and r<=20 for r in ranks)/len(ranks),"mrr":sum(1/r if r else 0 for r in ranks)/len(ranks)}
def retrieval(embed):
    data=load();rows=data["rows"];cases=data["cases"]
    vectors=np.stack([embed(r["text"]) for r in rows])
    out=[]
    for c in cases:
        scores=vectors@embed(c["query"])
        assert np.isfinite(scores).all()
        order=sorted(range(len(rows)),key=lambda i:(-float(scores[i]),i))
        targets={i for i,r in enumerate(rows) if r["title"]==c["title"] and r["author"]==c["author"]}
        assert targets
        rank=next(j+1 for j,i in enumerate(order) if i in targets)
        negatives={i for i,r in enumerate(rows) if r["title"]==c.get("hardNegative") and r["author"]==c["author"]}
        out.append({"id":c["id"],"target_rank":rank,"best_target_score":max(float(scores[i]) for i in targets),"hard_contrast_score":max((float(scores[i]) for i in negatives),default=None),"top20":[{"i":i,"score":float(scores[i])} for i in order[:20]],"top_author":rows[order[0]]["author"],"top_title":rows[order[0]]["title"],"target_title":c["title"],"target_author":c["author"],"query":c["query"]})
    report={"development_only":True,"clinical_validation":False,"model":"DistilUSE U8U8 ONNX host","corpus_size":len(rows),"metrics":stats(out,"target_rank"),"cases":out}
    save("theory-retrieval.json",report)
    print("ECO theory retrieval",report["metrics"],flush=True)
    for r in out:
        if r["target_rank"]!=1: print("ECO retrieval miss",r["id"],r["target_title"],r["top_title"],r["target_rank"],flush=True)
def reranking(score):
    data=load();rows=data["rows"];cases={c["id"]:c for c in data["cases"]}
    old=json.loads((ROOT/"theory-retrieval.json").read_text(encoding="utf-8"))
    out=[]
    for r in old["cases"]:
        c=cases[r["id"]]
        ranked=sorted([(h["i"],float(score(c["query"],rows[h["i"]]["text"]))) for h in r["top20"]],key=lambda x:(-x[1],x[0]))
        assert all(math.isfinite(x[1]) for x in ranked)
        rank=next((j+1 for j,(i,_) in enumerate(ranked) if rows[i]["title"]==c["title"] and rows[i]["author"]==c["author"]),None)
        out.append({"id":c["id"],"retrieval_rank":r["target_rank"],"rerank_rank":rank,"top_author":rows[ranked[0][0]]["author"],"top_title":rows[ranked[0][0]]["title"],"target_title":c["title"],"target_author":c["author"],"query":c["query"],"top20":[{"i":i,"logit":s} for i,s in ranked]})
    report={"development_only":True,"clinical_validation":False,"model":"mMARCO ONNX host","candidate_count":20,"metrics":stats(out,"rerank_rank"),"cases":out}
    save("theory-reranking.json",report)
    print("ECO theory reranking",report["metrics"],flush=True)
    for r in out:
        if r["rerank_rank"]!=1: print("ECO rerank miss",r["id"],r["target_title"],r["top_title"],r["rerank_rank"],flush=True)
