// Run from an authenticated Firebase Admin SDK environment.
// Usage: GOOGLE_APPLICATION_CREDENTIALS=/path/service-account.json node set-admin-claim.mjs ADMIN_UID
import { initializeApp, applicationDefault } from 'firebase-admin/app';
import { getAuth } from 'firebase-admin/auth';
initializeApp({ credential: applicationDefault() });
const uid = process.argv[2];
if (!uid) throw new Error('Usage: node set-admin-claim.mjs ADMIN_UID');
await getAuth().setCustomUserClaims(uid, { admin: true });
console.log(`Admin claim assigned to ${uid}. Sign out and sign in again in the app.`);
