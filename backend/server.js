import express from "express";
import multer from "multer";
import dotenv from "dotenv";
import fs from "node:fs/promises";
dotenv.config();
const app = express();
const upload = multer({ dest: "uploads/", limits: { fileSize: 25 * 1024 * 1024 } });
app.get("/health", (_req,res)=>res.json({ok:true}));
app.post("/api/ocr", upload.single("file"), async (req,res)=>{
  try {
    if (!req.file) return res.status(400).json({error:"Missing file"});
    const provider=req.body.provider || "mistral";
    const model=req.body.model || "PaddlePaddle/PaddleOCR-VL";
    const buffer=await fs.readFile(req.file.path);
    const mime=req.file.mimetype || "application/octet-stream";
    let text="";
    if(provider==="mistral"){
      if(!process.env.MISTRAL_API_KEY) throw new Error("MISTRAL_API_KEY is missing");
      const dataUrl=`data:${mime};base64,${buffer.toString("base64")}`;
      const r=await fetch("https://api.mistral.ai/v1/ocr",{method:"POST",headers:{"Authorization":`Bearer ${process.env.MISTRAL_API_KEY}`,"Content-Type":"application/json"},body:JSON.stringify({model:"mistral-ocr-latest",document:{type:"document_url",document_url:dataUrl}})});
      const j=await r.json(); if(!r.ok) return res.status(r.status).json(j);
      text=(j.pages||[]).map(p=>p.markdown||"").join("\n\n");
    } else if(provider==="huggingface"){
      if(!process.env.HUGGINGFACE_API_KEY) throw new Error("HUGGINGFACE_API_KEY is missing");
      const dataUrl=`data:${mime};base64,${buffer.toString("base64")}`;
      const r=await fetch("https://router.huggingface.co/v1/chat/completions",{method:"POST",headers:{"Authorization":`Bearer ${process.env.HUGGINGFACE_API_KEY}`,"Content-Type":"application/json"},body:JSON.stringify({model,messages:[{role:"user",content:[{type:"text",text:"Extract all text faithfully. Preserve paragraphs and reading order."},{type:"image_url",image_url:{url:dataUrl}}]}],max_tokens:4000})});
      const j=await r.json(); if(!r.ok) return res.status(r.status).json(j);
      text=j.choices?.[0]?.message?.content || JSON.stringify(j);
    } else { return res.status(400).json({error:"Unsupported provider"}); }
    res.json({text});
  } catch(e){res.status(500).json({error:e.message||"OCR failed"});}
  finally { if(req.file) await fs.unlink(req.file.path).catch(()=>{}); }
});
app.listen(process.env.PORT||3000,()=>console.log("OCR backend ready"));
