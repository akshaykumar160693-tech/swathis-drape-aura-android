import { initializeApp } from "firebase-admin/app";
import { getFirestore, FieldValue } from "firebase-admin/firestore";
import { getMessaging } from "firebase-admin/messaging";
import { onCall, HttpsError } from "firebase-functions/v2/https";
import { onDocumentCreated } from "firebase-functions/v2/firestore";

initializeApp();
const db = getFirestore();
const region = "asia-south1";

function requireAdmin(request: { auth?: { token: Record<string, unknown> } | null }) {
  if (!request.auth || request.auth.token.admin !== true) {
    throw new HttpsError("permission-denied", "Admin access required.");
  }
}

export const createBooking = onCall({ region, enforceAppCheck: false }, async (request) => {
  if (!request.auth) throw new HttpsError("unauthenticated", "Sign in before booking.");
  const { slotId, serviceId, customerName, phone, utr } = request.data as Record<string, string>;
  if (![slotId, serviceId, customerName, phone, utr].every(v => typeof v === "string" && v.trim().length > 0)) {
    throw new HttpsError("invalid-argument", "Complete all booking and payment fields.");
  }
  if (!/^\d{10}$/.test(phone)) throw new HttpsError("invalid-argument", "Enter a valid 10-digit mobile number.");
  const slotRef = db.collection("slots").doc(slotId);
  const serviceRef = db.collection("services").doc(serviceId);
  const bookingRef = db.collection("bookings").doc();
  const booking = await db.runTransaction(async tx => {
    const [slotSnap, serviceSnap] = await Promise.all([tx.get(slotRef), tx.get(serviceRef)]);
    if (!slotSnap.exists || slotSnap.get("available") !== true) throw new HttpsError("failed-precondition", "This appointment slot is no longer available.");
    if (!serviceSnap.exists) throw new HttpsError("not-found", "Service not found.");
    const total = Number(serviceSnap.get("price"));
    if (!Number.isInteger(total) || total < 1) throw new HttpsError("failed-precondition", "Service price is not configured.");
    const advance = Math.max(1, Math.ceil(total * 0.20));
    const data = {
      ownerUid: request.auth!.uid,
      customerName: customerName.trim().slice(0, 80), phone, utr: utr.trim().slice(0, 80),
      serviceId, serviceName: serviceSnap.get("name"), date: slotSnap.get("date"), time: slotSnap.get("time"),
      total, advance, status: "Pending verification", createdAt: FieldValue.serverTimestamp()
    };
    tx.update(slotRef, { available: false, heldByBookingId: bookingRef.id, slotStatus: "Pending verification" });
    tx.create(bookingRef, data);
    return { id: bookingRef.id, ...data };
  });
  return { bookingId: booking.id, status: booking.status, advance: booking.advance };
});

export const reviewBooking = onCall({ region }, async (request) => {
  requireAdmin(request);
  const { bookingId, approve } = request.data as { bookingId: string; approve: boolean };
  if (!bookingId || typeof approve !== "boolean") throw new HttpsError("invalid-argument", "Booking ID and decision are required.");
  const bookingRef = db.collection("bookings").doc(bookingId);
  await db.runTransaction(async tx => {
    const bookingSnap = await tx.get(bookingRef);
    if (!bookingSnap.exists) throw new HttpsError("not-found", "Booking not found.");
    if (bookingSnap.get("status") !== "Pending verification") throw new HttpsError("failed-precondition", "This booking has already been reviewed.");
    const slotQuery = db.collection("slots").where("heldByBookingId", "==", bookingId).limit(1);
    const slotSnap = await tx.get(slotQuery);
    tx.update(bookingRef, { status: approve ? "Confirmed" : "Rejected", reviewedAt: FieldValue.serverTimestamp(), reviewedBy: request.auth!.uid });
    if (!approve && !slotSnap.empty) tx.update(slotSnap.docs[0].ref, { available: true, heldByBookingId: FieldValue.delete(), slotStatus: "Available" });
    if (approve && !slotSnap.empty) tx.update(slotSnap.docs[0].ref, { available: false, slotStatus: "Booked" });
  });
  return { ok: true };
});

export const notifyAdminOnBooking = onDocumentCreated({ document: "bookings/{bookingId}", region }, async event => {
  const b = event.data?.data();
  if (!b) return;
  await getMessaging().send({ topic: "drape-aura-admin", notification: { title: "New booking request", body: `${b.customerName} • ${b.serviceName} • ${b.date} ${b.time}` }, data: { bookingId: event.params.bookingId } });
});
