import express from "express";
import multer from "multer";
import dotenv from "dotenv";
import fs from "node:fs/promises";
dotenv.config();

const app = express();
const upload = multer({ dest: "uploads/", limits: { fileSize: 80 * 1024 * 1024 } });
app.get("/health", (_req, res) => res.json({ ok: true }));

app.post("/api/ocr", upload.single("file"), async (req, res) => {
  try {
    if (!req.file) return res.status(400).json({ error: "Missing file" });
    const provider = req.body.provider || "mistral";
    const model = req.body.model || "mistral-ocr-latest";
    const buffer = await fs.readFile(req.file.path);
    const mime = req.file.mimetype || "application/octet-stream";
    const dataUrl = `data:${mime};base64,${buffer.toString("base64")}`;
    let text = "";

    if (provider === "mistral") {
      if (!process.env.MISTRAL_API_KEY) throw new Error("MISTRAL_API_KEY is missing");
      const isPdf = mime === "application/pdf";
      const document = isPdf
        ? { type: "document_url", document_url: dataUrl }
        : { type: "image_url", image_url: dataUrl };
      const r = await fetch("https://api.mistral.ai/v1/ocr", {
        method: "POST",
        headers: { "Authorization": `Bearer ${process.env.MISTRAL_API_KEY}`, "Content-Type": "application/json" },
        body: JSON.stringify({ model: "mistral-ocr-latest", document })
      });
      const j = await r.json();
      if (!r.ok) return res.status(r.status).json(j);
      text = (j.pages || []).map((p, i) => `--- الصفحة ${i + 1} ---\n${p.markdown || ""}`).join("\n\n");
    } else if (provider === "huggingface") {
      if (!process.env.HUGGINGFACE_API_KEY) throw new Error("HUGGINGFACE_API_KEY is missing");
      if (mime === "application/pdf") return res.status(400).json({ error: "PDF for Hugging Face is sent page-by-page by the Android app. Send an image instead." });
      const r = await fetch(process.env.HUGGINGFACE_CHAT_URL || "https://router.huggingface.co/v1/chat/completions", {
        method: "POST",
        headers: { "Authorization": `Bearer ${process.env.HUGGINGFACE_API_KEY}`, "Content-Type": "application/json" },
        body: JSON.stringify({
          model,
          messages: [{ role: "user", content: [
            { type: "text", text: "Read this document image. Extract all visible text faithfully, preserve its original language, paragraph order, tables when possible, and do not translate or summarize." },
            { type: "image_url", image_url: { url: dataUrl } }
          ] }],
          max_tokens: 8000
        })
      });
      const j = await r.json();
      if (!r.ok) return res.status(r.status).json(j);
      text = j.choices?.[0]?.message?.content || JSON.stringify(j);
    } else {
      return res.status(400).json({ error: "Unsupported provider. Use mistral or huggingface." });
    }
    return res.json({ text });
  } catch (e) {
    return res.status(500).json({ error: e.message || "OCR failed" });
  } finally {
    if (req.file) await fs.unlink(req.file.path).catch(() => {});
  }
});

app.listen(process.env.PORT || 3000, () => console.log("OCR Hub backend ready"));
