package com.swathisdrapeaura.app

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.Locale

private const val ADMIN_UID = "bv3w5BFoq0YRMBZTlaB1cmXtIPH2"
private const val ADMIN_EMAIL = "rishir.santhosh@gmail.com"
private const val DEFAULT_UPI = "rishir.santhosh@okicici"

private val Plum = Color(0xFF321044)
private val Purple = Color(0xFF54216C)
private val Gold = Color(0xFFC49A45)
private val PaleGold = Color(0xFFF2E4C5)
private val Cream = Color(0xFFFCF8F1)
private val Ink = Color(0xFF281C2E)
private val Muted = Color(0xFF796D7C)

private data class ServiceItem(val id: String, val name: String, val price: Int)
private data class SlotItem(val id: String, val date: String, val time: String, val available: Boolean)
private data class BookingItem(
    val id: String, val ownerUid: String, val customer: String, val phone: String,
    val service: String, val date: String, val time: String, val total: Int,
    val advance: Int, val utr: String, val status: String, val slotId: String
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { DrapeAuraApp() }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DrapeAuraApp() {
    val auth = remember { FirebaseAuth.getInstance() }
    val db = remember { FirebaseFirestore.getInstance() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var currentUid by remember { mutableStateOf(auth.currentUser?.uid) }
    var isAdmin by remember { mutableStateOf(auth.currentUser?.uid == ADMIN_UID) }
    var page by remember { mutableStateOf("home") }
    var services by remember { mutableStateOf(emptyList<ServiceItem>()) }
    var slots by remember { mutableStateOf(emptyList<SlotItem>()) }
    var bookings by remember { mutableStateOf(emptyList<BookingItem>()) }
    var upiId by remember { mutableStateOf(DEFAULT_UPI) }
    var email by remember { mutableStateOf(ADMIN_EMAIL) }
    var password by remember { mutableStateOf("") }
    var customerName by remember { mutableStateOf("") }
    var customerPhone by remember { mutableStateOf("") }
    var slotDate by remember { mutableStateOf("") }
    var slotTime by remember { mutableStateOf("") }
    var selectedService by remember { mutableStateOf<ServiceItem?>(null) }
    var selectedSlot by remember { mutableStateOf<SlotItem?>(null) }
    var message by remember { mutableStateOf("Welcome to your draping studio") }
    var busy by remember { mutableStateOf(false) }
    var showBookingSheet by remember { mutableStateOf(false) }
    val bookingSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun launchTask(block: suspend () -> Unit) {
        scope.launch {
            busy = true
            try { block() } catch (e: Exception) {
                message = e.localizedMessage ?: "Something went wrong. Please try again."
            } finally { busy = false }
        }
    }

    LaunchedEffect(Unit) {
        try {
            if (auth.currentUser == null) auth.signInAnonymously().await()
            currentUid = auth.currentUser?.uid
            isAdmin = currentUid == ADMIN_UID
        } catch (e: Exception) {
            message = "Connection issue: ${e.localizedMessage ?: "Please check internet"}"
        }
    }

    DisposableEffect(Unit) {
        val serviceListener = db.collection("services").addSnapshotListener { snap, _ ->
            services = snap?.documents?.map { d ->
                ServiceItem(d.id, d.getString("name") ?: d.id, (d.getLong("price") ?: 0L).toInt())
            }?.sortedBy { it.name } ?: emptyList()
        }
        val slotListener = db.collection("slots").addSnapshotListener { snap, _ ->
            slots = snap?.documents?.map { d ->
                SlotItem(d.id, d.getString("date") ?: "", d.getString("time") ?: "", d.getBoolean("available") ?: false)
            }?.sortedWith(compareBy<SlotItem> { it.date }.thenBy { it.time }) ?: emptyList()
        }
        val settingsListener = db.collection("settings").document("business").addSnapshotListener { snap, _ ->
            upiId = snap?.getString("upiId")?.takeIf { it.isNotBlank() } ?: DEFAULT_UPI
        }
        return@DisposableEffect onDispose {
            serviceListener.remove(); slotListener.remove(); settingsListener.remove()
        }
    }

    DisposableEffect(currentUid, isAdmin) {
        val uid = currentUid
        if (uid == null) return@DisposableEffect onDispose { }
        val query = if (isAdmin) db.collection("bookings") else db.collection("bookings").whereEqualTo("ownerUid", uid)
        val listener = query.addSnapshotListener { snap, _ ->
            bookings = snap?.documents?.map { d ->
                BookingItem(
                    d.id, d.getString("ownerUid") ?: "", d.getString("customerName") ?: "",
                    d.getString("phone") ?: "", d.getString("serviceName") ?: "",
                    d.getString("date") ?: "", d.getString("time") ?: "",
                    (d.getLong("total") ?: 0L).toInt(), (d.getLong("advance") ?: 0L).toInt(),
                    d.getString("utr") ?: "", d.getString("status") ?: "Awaiting payment",
                    d.getString("slotId") ?: ""
                )
            }?.sortedByDescending { it.date + it.time } ?: emptyList()
        }
        onDispose { listener.remove() }
    }

    suspend fun seedDefaultsIfNeeded() {
        val existing = db.collection("services").get().await()
        val defaults = listOf(
            "bridal-draping" to ("Bridal Draping" to 1200),
            "madisar-draping" to ("Madisar Draping" to 1500),
            "bridesmaid-draping" to ("Bridesmaid Draping" to 600),
            "prepleated-draping" to ("Pre-pleated Saree Draping" to 500),
            "pressed-pleats" to ("Pressed Pleats" to 500),
            "fluffy-pleats" to ("Fluffy Pleats" to 800)
        )
        val batch = db.batch()
        defaults.filter { pair -> !existing.documents.any { it.id == pair.first } }.forEach { (id, pair) ->
            batch.set(db.collection("services").document(id), mapOf("name" to pair.first, "price" to pair.second, "active" to true))
        }
        batch.set(db.collection("settings").document("business"), mapOf("upiId" to DEFAULT_UPI, "businessName" to "Swathi's Drape Aura"), com.google.firebase.firestore.SetOptions.merge())
        batch.commit().await()
    }

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Purple, onPrimary = Color.White, secondary = Gold, onSecondary = Plum,
            background = Cream, surface = Color.White, onSurface = Ink, surfaceVariant = PaleGold,
            onSurfaceVariant = Muted
        )
    ) {
        Scaffold(
            containerColor = Cream,
            topBar = {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(painterResource(R.drawable.brand_emblem), null, Modifier.size(42.dp).clip(CircleShape), contentScale = ContentScale.Crop)
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text("SWATHI'S DRAPE AURA", fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 0.5.sp, color = Plum)
                                Text("WE DRAPE. YOU SHINE.", fontSize = 9.sp, letterSpacing = 1.5.sp, color = Gold)
                            }
                        }
                    },
                    actions = {
                        TextButton(onClick = { page = if (isAdmin) "studio" else "login" }) {
                            Text(if (isAdmin) "STUDIO" else "ADMIN", color = Purple, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Cream)
                )
            },
            bottomBar = {
                NavigationBar(containerColor = Color.White, contentColor = Purple) {
                    NavigationBarItem(selected = page == "home" || page == "book", onClick = { page = "home" }, icon = { Icon(Icons.Default.Home, null) }, label = { Text("Explore") })
                    NavigationBarItem(selected = page == "bookings", onClick = { page = "bookings" }, icon = { Icon(Icons.Default.EventAvailable, null) }, label = { Text("My bookings") })
                    if (isAdmin) NavigationBarItem(selected = page == "studio", onClick = { page = "studio" }, icon = { Icon(Icons.Default.Storefront, null) }, label = { Text("Studio") })
                }
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                contentPadding = PaddingValues(top = 12.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    if (message.isNotBlank()) Text(message, color = Purple, style = MaterialTheme.typography.labelMedium)
                }
                when (page) {
                    "login" -> {
                        item { BrandCard() }
                        item {
                            Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                                Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Icon(Icons.Default.Lock, null, tint = Gold, modifier = Modifier.size(30.dp))
                                    Text("Studio administrator", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Plum)
                                    Text("Sign in with the registered studio account.", color = Muted)
                                    OutlinedTextField(email, { email = it }, Modifier.fillMaxWidth(), label = { Text("Admin email") }, singleLine = true, readOnly = true)
                                    OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Password") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                                    Button(
                                        enabled = !busy && email.trim().equals(ADMIN_EMAIL, true) && password.length >= 6,
                                        onClick = {
                                            launchTask {
                                                val result = auth.signInWithEmailAndPassword(email.trim(), password).await()
                                                val uid = result.user?.uid
                                                if (uid != ADMIN_UID) {
                                                    auth.signOut()
                                                    auth.signInAnonymously().await()
                                                    currentUid = auth.currentUser?.uid
                                                    isAdmin = false
                                                    error("This account is not the configured studio administrator.")
                                                }
                                                currentUid = uid
                                                isAdmin = true
                                                seedDefaultsIfNeeded()
                                                password = ""
                                                page = "studio"
                                                message = "Welcome to your studio dashboard"
                                            }
                                        }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)
                                    ) { Text(if (busy) "Signing in…" else "Sign in securely") }
                                    Text("Admin access is tied to the Firebase UID configured in the database security rules.", style = MaterialTheme.typography.bodySmall, color = Muted)
                                }
                            }
                        }
                    }
                    "home" -> {
                        item { PremiumHero() }
                        item { GalleryCarousel() }
                        item {
                            OfferBanner(
                                title = "DECEMBER DHAMAKA OFFER",
                                headline = "PLEATS UPTO 15% OFF",
                                subtitle = "A little extra sparkle for every celebration.",
                                validity = "Offer valid till January 15, 2027"
                            )
                        }
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("THE STUDIO MENU", color = Gold, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 2.sp)
                                Text("Signature services", style = MaterialTheme.typography.headlineSmall, color = Plum, fontWeight = FontWeight.Bold)
                                Text("Thoughtful draping. Beautifully finished details.", color = Muted)
                            }
                        }
                        item {
                            val normal = services.firstOrNull { it.id == "prepleated-draping" }?.let { it.copy(name = "Normal Saree Prepleat") } ?: ServiceItem("prepleated-draping", "Normal Saree Prepleat", 500)
                            val fluffy = services.firstOrNull { it.id == "fluffy-pleats" } ?: ServiceItem("fluffy-pleats", "Fluffy Pleat", 800)
                            val madisarRaw = services.firstOrNull { it.id == "madisar-draping" }
                            val madisar = when (madisarRaw?.price) {
                                null, 1400 -> ServiceItem("madisar-draping", "Madisar", 1500)
                                else -> madisarRaw!!.copy(name = "Madisar")
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                                PriceTile(normal, Modifier.weight(1f)) { selectedService = normal; selectedSlot = null; showBookingSheet = true }
                                PriceTile(fluffy, Modifier.weight(1f)) { selectedService = fluffy; selectedSlot = null; showBookingSheet = true }
                                PriceTile(madisar, Modifier.weight(1f)) { selectedService = madisar; selectedSlot = null; showBookingSheet = true }
                            }
                        }
                        item { BookingCallToAction { selectedService = ServiceItem("prepleated-draping", "Normal Saree Prepleat", 500); selectedSlot = null; showBookingSheet = true } }
                        item { Text("A minimum 20% non-refundable advance is required to request a slot. Appointments are confirmed after UPI payment verification.", color = Muted, style = MaterialTheme.typography.bodySmall) }
                    }
                    "book" -> {
                        val service = selectedService
                        if (service != null) {
                            item {
                                Text("RESERVE YOUR APPOINTMENT", color = Gold, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.5.sp)
                                Text(service.name, style = MaterialTheme.typography.headlineSmall, color = Plum, fontWeight = FontWeight.Bold)
                                Text("Service total ₹${service.price}  •  20% advance ₹${advanceFor(service.price)}", color = Muted)
                            }
                            item {
                                Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp)) {
                                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        OutlinedTextField(customerName, { customerName = it }, Modifier.fillMaxWidth(), label = { Text("Your full name") }, singleLine = true)
                                        OutlinedTextField(customerPhone, { customerPhone = it.filter(Char::isDigit).take(10) }, Modifier.fillMaxWidth(), label = { Text("Mobile number") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
                                        Text("Choose an available appointment", fontWeight = FontWeight.Bold, color = Plum)
                                        val availableSlots = slots.filter { it.available && isFutureOrToday(it.date) }
                                        if (availableSlots.isEmpty()) Text("No appointment slots are available right now. Please check again later.", color = Muted)
                                        availableSlots.forEach { sl ->
                                            FilterChip(
                                                selected = selectedSlot?.id == sl.id,
                                                onClick = { selectedSlot = sl },
                                                label = { Text("${sl.date}  ·  ${sl.time}") },
                                                leadingIcon = { Icon(Icons.Default.CalendarMonth, null) }
                                            )
                                        }
                                        Button(
                                            enabled = !busy && customerName.isNotBlank() && customerPhone.length == 10 && selectedSlot != null,
                                            onClick = {
                                                launchTask {
                                                    val uid = auth.currentUser?.uid ?: error("Please reconnect and try again")
                                                    val slot = selectedSlot ?: error("Choose a time slot")
                                                    val bookingRef = db.collection("bookings").document()
                                                    val slotRef = db.collection("slots").document(slot.id)
                                                    val advance = advanceFor(service.price)
                                                    db.runTransaction { tx ->
                                                        val slotSnap = tx.get(slotRef)
                                                        if (slotSnap.getBoolean("available") != true) throw IllegalStateException("That slot has just been booked. Please choose another.")
                                                        val data = mapOf(
                                                            "ownerUid" to uid,
                                                            "customerName" to customerName.trim(),
                                                            "phone" to customerPhone,
                                                            "serviceId" to service.id,
                                                            "serviceName" to service.name,
                                                            "date" to slot.date,
                                                            "time" to slot.time,
                                                            "slotId" to slot.id,
                                                            "total" to service.price,
                                                            "advance" to advance,
                                                            "utr" to "",
                                                            "status" to "Awaiting payment",
                                                            "createdAt" to FieldValue.serverTimestamp()
                                                        )
                                                        tx.update(slotRef, mapOf("available" to false, "bookingId" to bookingRef.id, "reservedBy" to uid, "reservedAt" to FieldValue.serverTimestamp()))
                                                        tx.set(bookingRef, data)
                                                        bookingRef.id
                                                    }.await()
                                                    customerName = ""; customerPhone = ""; selectedSlot = null
                                                    page = "bookings"
                                                    message = "Slot reserved. Complete your UPI advance and submit the UTR."
                                                    openUpiPayment(context, upiId, advance, bookingRef.id)
                                                }
                                            }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)
                                        ) { Text(if (busy) "Reserving…" else "Reserve & pay ₹${advanceFor(service.price)}") }
                                    }
                                }
                            }
                            item { Text("Your slot is held once reserved. If payment is not completed, contact the studio to release it. The advance is non-refundable after payment.", color = Muted, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                    "bookings" -> {
                        item {
                            Text("YOUR APPOINTMENTS", color = Gold, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.5.sp)
                            Text(if (isAdmin) "All booking requests" else "Booking history", style = MaterialTheme.typography.headlineSmall, color = Plum, fontWeight = FontWeight.Bold)
                        }
                        if (bookings.isEmpty()) item { EmptyState("No bookings yet", "Your appointments will appear here after you reserve a slot.") }
                        items(bookings, key = { it.id }) { booking ->
                            BookingCard(
                                booking = booking,
                                admin = isAdmin,
                                onPay = { openUpiPayment(context, upiId, booking.advance, booking.id) },
                                onSubmitUtr = { ref -> launchTask { db.collection("bookings").document(booking.id).update(mapOf("utr" to ref.trim(), "status" to "Pending verification", "updatedAt" to FieldValue.serverTimestamp())).await(); message = "UTR submitted. Swathi will verify the payment." } },
                                onReview = { approve -> launchTask { reviewBooking(db, booking, approve); message = if (approve) "Booking confirmed" else "Booking rejected and slot released" } }
                            )
                        }
                    }
                    "studio" -> if (isAdmin) {
                        item { BrandCard() }
                        item {
                            Text("STUDIO DASHBOARD", color = Gold, fontWeight = FontWeight.Bold, fontSize = 11.sp, letterSpacing = 1.5.sp)
                            Text("Good to see you, Swathi", style = MaterialTheme.typography.headlineSmall, color = Plum, fontWeight = FontWeight.Bold)
                            Text("Manage services, publish appointment times and verify advances.", color = Muted)
                        }
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                MetricCard("${slots.count { it.available }}", "Open slots", Modifier.weight(1f))
                                MetricCard("${bookings.count { it.status == "Pending verification" }}", "To verify", Modifier.weight(1f))
                            }
                        }
                        item { SectionTitle("Service pricing") }
                        items(services, key = { "price-${it.id}" }) { s -> PriceEditor(s) { newPrice -> launchTask { require(newPrice in 1..100000) { "Enter a valid price" }; db.collection("services").document(s.id).update("price", newPrice).await(); message = "${s.name} price updated" } } }
                        item { SectionTitle("UPI payment details") }
                        item { UpiEditor(upiId) { newUpi -> launchTask { require(newUpi.contains("@") && newUpi.length <= 100) { "Enter a valid UPI ID" }; db.collection("settings").document("business").set(mapOf("upiId" to newUpi, "businessName" to "Swathi's Drape Aura"), com.google.firebase.firestore.SetOptions.merge()).await(); message = "UPI ID updated" } } }
                        item { SectionTitle("Publish appointment slots") }
                        item { SlotPublisher(slotDate, { slotDate = it }, slotTime, { slotTime = it }) { d, t -> launchTask { require(isValidDate(d)) { "Use a valid date in YYYY-MM-DD format" }; require(t.isNotBlank() && t.length <= 30) { "Enter a valid time" }; db.collection("slots").add(mapOf("date" to d, "time" to t, "available" to true, "createdAt" to FieldValue.serverTimestamp())).await(); slotDate = ""; slotTime = ""; message = "Appointment slot published" } } }
                        item { SectionTitle("Payment verification queue") }
                        val pending = bookings.filter { it.status == "Pending verification" }
                        if (pending.isEmpty()) item { EmptyState("All caught up", "No UPI references are waiting for verification.") }
                        items(pending, key = { "pending-${it.id}" }) { b ->
                            BookingCard(b, true, onPay = {}, onSubmitUtr = {}, onReview = { approve -> launchTask { reviewBooking(db, b, approve); message = if (approve) "Booking confirmed" else "Booking rejected and slot released" } })
                        }
                        item { TextButton(onClick = { launchTask { auth.signOut(); auth.signInAnonymously().await(); currentUid = auth.currentUser?.uid; isAdmin = false; page = "home"; message = "Signed out" } }) { Text("Sign out of studio") } }
                    } else {
                        item { EmptyState("Studio access required", "Sign in with the studio administrator account.") }
                    }
                }
                if (busy) item { LinearProgressIndicator(Modifier.fillMaxWidth(), color = Gold) }
            }
        }
        if (showBookingSheet) {
            ModalBottomSheet(
                onDismissRequest = { showBookingSheet = false },
                sheetState = bookingSheetState,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                containerColor = Color.White,
                scrimColor = Color.Black.copy(alpha = 0.56f),
                dragHandle = { BottomSheetDefaults.DragHandle(color = Color(0xFFD8D0D9)) }
            ) {
                BookingBottomSheet(
                    service = selectedService,
                    slots = slots.filter { it.available && isFutureOrToday(it.date) },
                    customerName = customerName,
                    onNameChange = { customerName = it },
                    customerPhone = customerPhone,
                    onPhoneChange = { customerPhone = it.filter(Char::isDigit).take(10) },
                    selectedSlot = selectedSlot,
                    onSlotSelected = { selectedSlot = it },
                    busy = busy,
                    title = "Book your slot with Swathi's Drape Aura",
                    description = "Choose your service, share your details and select a time that works for you.",
                    onClose = { showBookingSheet = false },
                    onReserve = {
                        val service = selectedService ?: error("Choose a service first")
                        launchTask {
                            val uid = auth.currentUser?.uid ?: error("Please reconnect and try again")
                            val slot = selectedSlot ?: error("Choose an appointment time")
                            val bookingRef = db.collection("bookings").document()
                            val slotRef = db.collection("slots").document(slot.id)
                            val advance = advanceFor(service.price)
                            db.runTransaction { tx ->
                                val slotSnap = tx.get(slotRef)
                                if (slotSnap.getBoolean("available") != true) throw IllegalStateException("That slot has just been booked. Please choose another.")
                                val data = mapOf(
                                    "ownerUid" to uid, "customerName" to customerName.trim(), "phone" to customerPhone,
                                    "serviceId" to service.id, "serviceName" to service.name, "date" to slot.date,
                                    "time" to slot.time, "slotId" to slot.id, "total" to service.price,
                                    "advance" to advance, "utr" to "", "status" to "Awaiting payment",
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                                tx.update(slotRef, mapOf("available" to false, "bookingId" to bookingRef.id, "reservedBy" to uid, "reservedAt" to FieldValue.serverTimestamp()))
                                tx.set(bookingRef, data)
                                bookingRef.id
                            }.await()
                            val amount = advanceFor(service.price)
                            customerName = ""; customerPhone = ""; selectedSlot = null
                            showBookingSheet = false
                            page = "bookings"
                            message = "Slot reserved. Complete your UPI advance and submit the UTR."
                            openUpiPayment(context, upiId, amount, bookingRef.id)
                        }
                    }
                )
            }
        }
    }
}

private fun advanceFor(total: Int) = ((total + 4) / 5).coerceAtLeast(1)

private fun isValidDate(value: String): Boolean = try { LocalDate.parse(value); true } catch (_: DateTimeParseException) { false }
private fun isFutureOrToday(value: String): Boolean = try { !LocalDate.parse(value).isBefore(LocalDate.now()) } catch (_: Exception) { false }

private fun openUpiPayment(context: android.content.Context, upi: String, amount: Int, bookingId: String) {
    val uri = Uri.parse("upi://pay?pa=${Uri.encode(upi)}&pn=${Uri.encode("Swathi's Drape Aura")}&am=$amount&cu=INR&tn=${Uri.encode("Drape Aura booking $bookingId")}")
    val intent = Intent(Intent.ACTION_VIEW, uri)
    context.startActivity(Intent.createChooser(intent, "Pay advance with UPI"))
}

private suspend fun reviewBooking(db: FirebaseFirestore, booking: BookingItem, approve: Boolean) {
    val bookingRef = db.collection("bookings").document(booking.id)
    val slotRef = db.collection("slots").document(booking.slotId)
    db.runTransaction { tx ->
        val bookingSnap = tx.get(bookingRef)
        if (bookingSnap.getString("status") != "Pending verification") throw IllegalStateException("This booking is no longer awaiting verification")
        if (approve) {
            tx.update(bookingRef, mapOf("status" to "Confirmed", "reviewedAt" to FieldValue.serverTimestamp()))
        } else {
            val slotSnap = tx.get(slotRef)
            tx.update(bookingRef, mapOf("status" to "Rejected", "reviewedAt" to FieldValue.serverTimestamp()))
            tx.update(slotRef, mapOf("available" to true, "bookingId" to FieldValue.delete(), "reservedBy" to FieldValue.delete(), "reservedAt" to FieldValue.delete()))
        }
        true
    }.await()
}

@Composable
private fun PremiumHero() {
    Card(shape = RoundedCornerShape(30.dp), colors = CardDefaults.cardColors(containerColor = Plum), elevation = CardDefaults.cardElevation(5.dp)) {
        Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF260A36), Color(0xFF5A2768), Color(0xFF9A6A62))))) {
            Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(color = Color.White.copy(alpha = .13f), shape = RoundedCornerShape(50)) {
                        Text("THE ART OF THE PERFECT DRAPE", Modifier.padding(horizontal = 12.dp, vertical = 7.dp), color = PaleGold, fontSize = 9.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Default.AutoAwesome, null, tint = Gold, modifier = Modifier.size(22.dp))
                }
                Text("Elegance in\nevery pleat.", color = Color.White, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.SemiBold)
                Text("Saree draping & pre-pleating, thoughtfully finished for your special moments.", color = Color(0xFFF1E7F1), style = MaterialTheme.typography.bodyMedium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Spa, null, tint = PaleGold, modifier = Modifier.size(17.dp))
                    Text("WE DRAPE. YOU SHINE.", color = PaleGold, fontSize = 10.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

private data class GallerySlide(val title: String, val subtitle: String, val tint: Color)

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GalleryCarousel() {
    val slides = listOf(
        GallerySlide("Signature drapes", "Grace in every detail", Color(0xFF6A315F)),
        GallerySlide("Fluffy pleats", "Volume, shape & finish", Color(0xFF9B654C)),
        GallerySlide("Traditional elegance", "Classic styles, beautifully done", Color(0xFF3F5360)),
        GallerySlide("Madisar styling", "A timeless tradition", Color(0xFF74513A)),
        GallerySlide("Made for your moments", "Celebrate in your own style", Color(0xFF65456F))
    )
    val pager = rememberPagerState(pageCount = { slides.size })
    LaunchedEffect(Unit) {
        while (true) {
            delay(5_000)
            pager.animateScrollToPage((pager.currentPage + 1) % slides.size)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("A GLIMPSE OF OUR WORK", color = Gold, fontWeight = FontWeight.Bold, fontSize = 10.sp, letterSpacing = 1.7.sp)
            Spacer(Modifier.weight(1f))
            Text("AUTO · 5 SEC", color = Muted, fontSize = 9.sp, letterSpacing = 1.sp)
        }
        HorizontalPager(state = pager, pageSpacing = 12.dp, contentPadding = PaddingValues(end = 28.dp)) { pageIndex ->
            val slide = slides[pageIndex]
            Card(shape = RoundedCornerShape(24.dp), modifier = Modifier.fillMaxWidth().height(190.dp), elevation = CardDefaults.cardElevation(3.dp)) {
                Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(slide.tint, Plum, Color(0xFF24152C))))) {
                    Image(painterResource(R.drawable.brand_emblem), null, Modifier.align(Alignment.CenterEnd).fillMaxHeight().width(175.dp).padding(8.dp), contentScale = ContentScale.Fit, alpha = .22f)
                    Column(Modifier.align(Alignment.BottomStart).padding(18.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text("SWATHI'S DRAPE AURA", color = PaleGold, fontSize = 9.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                        Text(slide.title, color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(slide.subtitle, color = Color.White.copy(alpha = .84f), style = MaterialTheme.typography.bodySmall)
                        Text("ADD YOUR ORIGINAL WORK PHOTO IN THE GALLERY", color = PaleGold, fontSize = 8.sp, letterSpacing = .8.sp)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            repeat(slides.size) { index ->
                val selected = pager.currentPage == index
                Box(Modifier.padding(horizontal = 3.dp).size(width = if (selected) 20.dp else 6.dp, height = 6.dp).clip(CircleShape).background(if (selected) Plum else Color(0xFFD8C9D9)))
            }
        }
    }
}

@Composable
private fun OfferBanner(title: String, headline: String, subtitle: String, validity: String) {
    Card(shape = RoundedCornerShape(24.dp), elevation = CardDefaults.cardElevation(4.dp)) {
        Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Color(0xFF321044), Color(0xFF6E2E68), Color(0xFFB07855))))) {
            Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, color = PaleGold, fontSize = 10.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Default.AutoAwesome, null, tint = PaleGold, modifier = Modifier.size(20.dp))
                }
                Text(headline, color = Color.White, fontSize = 25.sp, lineHeight = 29.sp, fontWeight = FontWeight.ExtraBold)
                Text(subtitle, color = Color.White.copy(alpha = .9f), style = MaterialTheme.typography.bodySmall)
                Surface(color = Color.White.copy(alpha = .14f), shape = RoundedCornerShape(50)) {
                    Text(validity, Modifier.padding(horizontal = 12.dp, vertical = 7.dp), color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun PriceTile(service: ServiceItem, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Card(modifier = modifier.height(156.dp).clickable(onClick = onClick), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(2.dp)) {
        Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 13.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(PaleGold), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Spa, null, tint = Plum, modifier = Modifier.size(20.dp))
            }
            Text(service.name, color = Ink, fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 2)
            Text("₹${service.price}", color = Plum, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("BOOK", color = Gold, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.width(3.dp)); Icon(Icons.Default.ArrowForward, null, tint = Gold, modifier = Modifier.size(12.dp))
            }
        }
    }
}

@Composable
private fun BookingCallToAction(onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Plum), elevation = CardDefaults.cardElevation(4.dp)) {
        Row(Modifier.fillMaxWidth().padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = .13f)), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.CalendarMonth, null, tint = PaleGold, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(13.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("BOOK YOUR SLOT", color = PaleGold, fontSize = 9.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold)
                Text("Book your Slot with Swathi's Drape Aura", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text("Choose your service & preferred time", color = Color.White.copy(alpha = .78f), fontSize = 11.sp)
            }
            Icon(Icons.Default.ArrowForward, null, tint = PaleGold, modifier = Modifier.size(22.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BookingBottomSheet(
    service: ServiceItem?, slots: List<SlotItem>, customerName: String, onNameChange: (String) -> Unit,
    customerPhone: String, onPhoneChange: (String) -> Unit, selectedSlot: SlotItem?,
    onSlotSelected: (SlotItem) -> Unit, busy: Boolean,
    title: String = "Book your appointment",
    description: String = "Share your details and choose an available slot.",
    onClose: () -> Unit, onReserve: () -> Unit
) {
    Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 22.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text("YOUR MOMENT, BEAUTIFULLY STYLED", color = Gold, fontSize = 9.sp, letterSpacing = 1.4.sp, fontWeight = FontWeight.Bold)
                Text(title, color = Plum, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Close booking") }
        }
        Text(description, color = Muted, style = MaterialTheme.typography.bodySmall)
        if (service != null) {
            Surface(color = Cream, shape = RoundedCornerShape(16.dp)) {
                Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(service.name, color = Plum, fontWeight = FontWeight.Bold)
                        Text("20% non-refundable booking advance", color = Muted, fontSize = 10.sp)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("₹${service.price}", color = Plum, fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
                        Text("Pay ₹${advanceFor(service.price)} now", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            Text("Select your service", color = Plum, fontWeight = FontWeight.Bold)
            Text("Choose one of the three service cards on the home screen before booking.", color = Muted, fontSize = 12.sp)
        }
        OutlinedTextField(customerName, onNameChange, Modifier.fillMaxWidth(), label = { Text("Your full name") }, singleLine = true, shape = RoundedCornerShape(14.dp))
        OutlinedTextField(customerPhone, onPhoneChange, Modifier.fillMaxWidth(), label = { Text("Mobile number") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true, shape = RoundedCornerShape(14.dp))
        Text("AVAILABLE APPOINTMENT SLOTS", color = Plum, fontSize = 10.sp, letterSpacing = 1.2.sp, fontWeight = FontWeight.Bold)
        if (slots.isEmpty()) Text("No slots are published yet. Please check back soon.", color = Muted, style = MaterialTheme.typography.bodySmall)
        else FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            slots.forEach { slot ->
                FilterChip(selected = selectedSlot?.id == slot.id, onClick = { onSlotSelected(slot) }, label = { Text("${slot.date} · ${slot.time}") }, leadingIcon = { Icon(Icons.Default.CalendarMonth, null, modifier = Modifier.size(16.dp)) })
            }
        }
        Button(
            enabled = !busy && service != null && customerName.isNotBlank() && customerPhone.length == 10 && selectedSlot != null,
            onClick = onReserve, modifier = Modifier.fillMaxWidth().height(54.dp), shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF315FEA))
        ) { Text(if (busy) "RESERVING YOUR SLOT…" else "CONTINUE · PAY ₹${service?.let { advanceFor(it.price) } ?: 0}", fontWeight = FontWeight.Bold, letterSpacing = .5.sp) }
        Text("Your slot is reserved only after the request succeeds. Payment is verified manually by the studio.", color = Muted, fontSize = 10.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun BrandCard() {
    Card(shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Image(painterResource(R.drawable.brand_logo), null, Modifier.fillMaxWidth().height(142.dp).padding(8.dp), contentScale = ContentScale.Fit)
    }
}

@Composable
private fun BrandHero() {
    Card(shape = RoundedCornerShape(28.dp), colors = CardDefaults.cardColors(containerColor = Plum)) {
        Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(Plum, Purple, Color(0xFF75426F))))) {
            Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("THE ART OF THE PERFECT DRAPE", color = PaleGold, fontSize = 10.sp, letterSpacing = 2.sp, fontWeight = FontWeight.Bold)
                Image(painterResource(R.drawable.brand_logo), null, Modifier.fillMaxWidth().height(125.dp).clip(RoundedCornerShape(12.dp)), contentScale = ContentScale.Fit)
                Text("Every pleat, a little more beautiful.", color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text("Saree draping & pre-pleating services crafted with care.", color = Color(0xFFE8DDEB), style = MaterialTheme.typography.bodyMedium)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Spa, null, tint = Gold, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("WE DRAPE. YOU SHINE.", color = PaleGold, fontSize = 10.sp, letterSpacing = 1.7.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ServiceCard(service: ServiceItem, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Color.White), elevation = CardDefaults.cardElevation(2.dp)) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(PaleGold), contentAlignment = Alignment.Center) {
                Icon(Icons.Default.Spa, null, tint = Plum, modifier = Modifier.size(25.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(service.name, color = Ink, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                Text("Beautifully finished, with care", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("₹${service.price}", color = Purple, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                Text("BOOK NOW  ›", color = Gold, fontSize = 9.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun BookingCard(
    booking: BookingItem, admin: Boolean, onPay: () -> Unit,
    onSubmitUtr: (String) -> Unit, onReview: (Boolean) -> Unit
) {
    var utr by remember(booking.id, booking.utr) { mutableStateOf(booking.utr) }
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(booking.service, color = Plum, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    Text("${booking.date}  ·  ${booking.time}", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
                StatusPill(booking.status)
            }
            Text("${booking.customer}  ·  ${booking.phone}", color = Ink, fontWeight = FontWeight.Medium)
            Text("Total ₹${booking.total}  ·  Advance ₹${booking.advance}  ·  Balance ₹${booking.total - booking.advance}", color = Muted, style = MaterialTheme.typography.bodySmall)
            if (booking.status == "Awaiting payment" && !admin) {
                Button(onClick = onPay, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Icon(Icons.Default.Payments, null); Spacer(Modifier.width(6.dp)); Text("Pay ₹${booking.advance} advance") }
                OutlinedTextField(utr, { utr = it }, Modifier.fillMaxWidth(), label = { Text("UPI transaction reference / UTR") }, singleLine = true)
                Button(enabled = utr.trim().length >= 6, onClick = { onSubmitUtr(utr) }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("Submit payment reference") }
            } else if (booking.utr.isNotBlank()) {
                Text("UPI reference: ${booking.utr}", color = Muted, style = MaterialTheme.typography.bodySmall)
            }
            if (admin && booking.status == "Pending verification") {
                Text("Verify the UTR in your bank / UPI app before approving.", color = Muted, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { onReview(true) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Icon(Icons.Default.CheckCircle, null); Spacer(Modifier.width(4.dp)); Text("Approve") }
                    OutlinedButton(onClick = { onReview(false) }, modifier = Modifier.weight(1f), shape = RoundedCornerShape(12.dp)) { Text("Reject & release") }
                }
            }
        }
    }
}

@Composable
private fun StatusPill(status: String) {
    val bg = when (status) { "Confirmed" -> Color(0xFFE4F2E8); "Rejected" -> Color(0xFFFBE8E8); "Pending verification" -> PaleGold; else -> Color(0xFFF0EAF3) }
    val fg = when (status) { "Confirmed" -> Color(0xFF23643B); "Rejected" -> Color(0xFF9A3434); else -> Plum }
    Surface(color = bg, shape = RoundedCornerShape(50)) { Text(status, Modifier.padding(horizontal = 10.dp, vertical = 6.dp), color = fg, fontSize = 10.sp, fontWeight = FontWeight.Bold) }
}

@Composable
private fun PriceEditor(service: ServiceItem, onSave: (Int) -> Unit) {
    var price by remember(service.id, service.price) { mutableStateOf(service.price.toString()) }
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp)) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(service.name, Modifier.weight(1f), color = Ink, fontWeight = FontWeight.Medium)
            OutlinedTextField(price, { price = it.filter(Char::isDigit).take(6) }, Modifier.width(105.dp), label = { Text("₹ Price") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            Spacer(Modifier.width(6.dp))
            Button(enabled = price.isNotBlank() && price.toIntOrNull() != service.price, onClick = { price.toIntOrNull()?.let(onSave) }, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) { Text("Save") }
        }
    }
}

@Composable
private fun UpiEditor(current: String, onSave: (String) -> Unit) {
    var value by remember(current) { mutableStateOf(current) }
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Customer payments will be directed to this UPI ID.", color = Muted, style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(value, { value = it.trim() }, Modifier.fillMaxWidth(), label = { Text("UPI ID") }, singleLine = true)
            Button(enabled = value.contains("@") && value != current, onClick = { onSave(value) }, modifier = Modifier.fillMaxWidth()) { Text("Save UPI ID") }
        }
    }
}

@Composable
private fun SlotPublisher(date: String, onDate: (String) -> Unit, time: String, onTime: (String) -> Unit, onAdd: (String, String) -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(18.dp)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            OutlinedTextField(date, onDate, Modifier.fillMaxWidth(), label = { Text("Date (YYYY-MM-DD)") }, placeholder = { Text("2026-12-25") }, singleLine = true)
            OutlinedTextField(time, onTime, Modifier.fillMaxWidth(), label = { Text("Available time") }, placeholder = { Text("10:00 AM") }, singleLine = true)
            Button(enabled = isValidDate(date) && time.isNotBlank(), onClick = { onAdd(date, time) }, modifier = Modifier.fillMaxWidth()) { Icon(Icons.Default.CalendarMonth, null); Spacer(Modifier.width(6.dp)); Text("Publish slot") }
        }
    }
}

@Composable
private fun MetricCard(value: String, label: String, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Plum)) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(value, color = PaleGold, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
            Text(label, color = Color.White, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun SectionTitle(value: String) {
    Text(value, color = Plum, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
}

@Composable
private fun EmptyState(title: String, subtitle: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Icon(Icons.Default.Spa, null, tint = Gold, modifier = Modifier.size(30.dp))
            Text(title, color = Plum, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(subtitle, color = Muted, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}
