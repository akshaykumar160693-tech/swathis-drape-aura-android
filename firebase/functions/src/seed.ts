import { initializeApp } from "firebase-admin/app";
import { getFirestore } from "firebase-admin/firestore";
initializeApp();
const db = getFirestore();
const defaults = [
  ["bridal-draping", "Bridal Draping", 1200],
  ["madisar-draping", "Madisar Draping", 1500],
  ["bridesmaid-draping", "Bridesmaid Draping", 600],
  ["prepleated-saree-draping", "Pre-pleated Saree Draping", 500],
  ["pressed-pleats", "Pressed Pleats", 500],
  ["fluffy-pleats", "Fluffy Pleats", 800]
] as const;
async function main() {
  const batch = db.batch();
  for (const [id, name, price] of defaults) batch.set(db.collection("services").doc(id), { name, price, active: true }, { merge: true });
  batch.set(db.collection("settings").doc("business"), { upiId: "rishir.santhosh@okicici", businessName: "Swathi's Drape Aura" }, { merge: true });
  await batch.commit();
  console.log("Default services and UPI settings seeded.");
}
main().catch(e => { console.error(e); process.exit(1); });
