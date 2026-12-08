package com.example.hostelfixfrontend.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.hostelfixfrontend.data.api.*
import com.example.hostelfixfrontend.data.local.GrievanceCache
import com.example.hostelfixfrontend.data.local.AnnouncementCache
import com.example.hostelfixfrontend.ui.theme.*
import com.example.hostelfixfrontend.viewmodel.HostelViewModel
import com.google.firebase.messaging.FirebaseMessaging

private enum class Page { HOME, REQUESTS, SERVICES, PROFILE, SIGN_IN, RESET, NEW_ISSUE, REQUEST_DETAIL, NOTIFICATIONS, ANNOUNCEMENTS, HELP, LEAVE, NEW_LEAVE, ROOM, ROOM_CHANGE, STAFF_HOME, STAFF_QUEUE, STAFF_DETAIL, LEAVE_REVIEW, ROOM_REVIEW, ADMIN_HOME, ADMIN_USERS, ADMIN_CATEGORIES, ADMIN_ANNOUNCEMENTS }

@Composable
fun HostelFixRoot(vm: HostelViewModel, onSsoClick: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    var page by remember { mutableStateOf(Page.HOME) }
    var previousPage by remember { mutableStateOf(Page.HOME) }
    var requestFilter by remember { mutableStateOf("Active") }
    var selectedRequestId by remember { mutableStateOf<String?>(null) }
    val role = state.profile?.role?.uppercase().orEmpty()
    val staffRole = role in listOf("STAFF", "WARDEN", "ADMIN")
    val managerRole = role in listOf("WARDEN", "ADMIN")
    val adminRole = role == "ADMIN"
    fun back() { page = when(page) { Page.RESET -> Page.SIGN_IN; Page.NEW_ISSUE, Page.NOTIFICATIONS, Page.ANNOUNCEMENTS, Page.HELP, Page.LEAVE, Page.ROOM, Page.STAFF_HOME, Page.ADMIN_HOME -> if(staffRole) Page.STAFF_HOME else Page.HOME; Page.NEW_LEAVE, Page.ROOM_CHANGE, Page.LEAVE_REVIEW, Page.ROOM_REVIEW -> Page.ROOM; Page.REQUEST_DETAIL, Page.STAFF_DETAIL -> if(staffRole) Page.STAFF_QUEUE else Page.REQUESTS; Page.ADMIN_USERS, Page.ADMIN_CATEGORIES, Page.ADMIN_ANNOUNCEMENTS -> Page.ADMIN_HOME; else -> if(staffRole) Page.STAFF_HOME else Page.HOME } }
    BackHandler(page != Page.HOME && page != Page.SIGN_IN) { back() }
    LaunchedEffect(state.profile?.id) {
        if (state.profile == null && !state.restoring) page = Page.SIGN_IN else if (state.profile != null) page = if (staffRole) Page.STAFF_HOME else Page.HOME
        if (state.profile != null) runCatching {
            FirebaseMessaging.getInstance().token.addOnSuccessListener { token -> vm.registerDevice(token) }
        }
    }
    if (state.restoring) { Box(Modifier.fillMaxSize().background(Cream), Alignment.Center) { CircularProgressIndicator(color = Forest) }; return }
    if (state.profile == null) {
        HavenAuth(page, state.busy, state.error, state.message, onSsoClick, onSignIn = { e,p -> vm.signIn(e,p) }, onReset = vm::requestPasswordReset, onResetConfirm=vm::confirmPasswordReset, navigate = { page = it })
        return
    }
    val tabPage = if (page == Page.HOME && staffRole) Page.STAFF_HOME else page
    LaunchedEffect(page) {
        when (page) {
            Page.HOME -> vm.refresh()
            Page.STAFF_HOME, Page.ADMIN_HOME -> vm.loadStaff()
            Page.REQUESTS, Page.STAFF_QUEUE -> vm.loadRequests()
            Page.SERVICES, Page.NEW_ISSUE, Page.ANNOUNCEMENTS -> vm.loadServices()
            Page.LEAVE, Page.LEAVE_REVIEW -> vm.loadLeave()
            Page.ROOM, Page.ROOM_REVIEW -> if (!staffRole || managerRole) { vm.loadRoom(); if (managerRole) vm.loadStaff() }
            Page.HELP -> vm.loadHelp()
            Page.NOTIFICATIONS -> vm.loadNotifications()
            else -> Unit
        }
    }
    Scaffold(containerColor = Cream, bottomBar = {
        if (page in listOf(Page.HOME, Page.REQUESTS, Page.SERVICES, Page.PROFILE, Page.STAFF_HOME, Page.STAFF_QUEUE, Page.ADMIN_HOME)) {
            NavigationBar(containerColor = Paper, tonalElevation = 8.dp) {
                val tabs = if (staffRole) {
                    buildList {
                        add(Triple(Page.STAFF_HOME, "Overview", Icons.Default.Dashboard))
                        add(Triple(Page.STAFF_QUEUE, "Queue", Icons.Default.Inbox))
                        if (managerRole) add(Triple(Page.ADMIN_HOME, "Manage", Icons.Default.Tune))
                        add(Triple(Page.PROFILE, "Profile", Icons.Default.Person))
                    }
                }
                else listOf(Triple(Page.HOME,"Home",Icons.Default.Home), Triple(Page.REQUESTS,"Requests",Icons.Default.ConfirmationNumber), Triple(Page.SERVICES,"Services",Icons.Default.GridView), Triple(Page.PROFILE,"Profile",Icons.Default.Person))
                tabs.forEach { (dest,label,icon) -> NavigationBarItem(selected = tabPage == dest, onClick = { page = dest }, icon = { Icon(icon, null) }, label = { Text(label, fontSize = 11.sp) }, colors = NavigationBarItemDefaults.colors(selectedIconColor = Forest, selectedTextColor = Forest, indicatorColor = MintSoft)) }
            }
        }
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (state.error != null) InlineNotice(state.error!!, true) { vm.clearMessage() }
            if (state.message != null) InlineNotice(state.message!!, false) { vm.clearMessage() }
            when(page) {
                Page.HOME -> ResidentHome(state.profile!!, state.grievances, state.announcements, onOpen = { page = it }, onRequest = { id -> selectedRequestId=id; vm.openGrievance(id); page=Page.REQUEST_DETAIL })
                Page.REQUESTS -> RequestList(state.grievances, requestFilter, { requestFilter=it }, { id -> selectedRequestId=id; vm.openGrievance(id); page=Page.REQUEST_DETAIL }, { page=Page.NEW_ISSUE }, vm::loadRequests)
                Page.SERVICES -> ServicesScreen(state.categories, { page=Page.NEW_ISSUE }, { page=Page.HELP }, vm::loadServices)
                Page.PROFILE -> ProfileScreen(state.profile!!, state.room, role == "STUDENT", managerRole, { page=Page.ROOM; vm.loadRoom() }, { page=Page.LEAVE; vm.loadLeave() }, { page=Page.HELP; vm.loadHelp() }, { page=Page.NOTIFICATIONS; vm.loadNotifications() }, { vm.signOut(); page=Page.SIGN_IN })
                Page.NEW_ISSUE -> NewIssueScreen(state.profile!!, state.categories, state.busy, { category, description, building, room, priority, photo -> vm.createGrievance(category, description, building, room, priority, photo); page=Page.REQUESTS }, back = { page=Page.REQUESTS })
                Page.REQUEST_DETAIL, Page.STAFF_DETAIL -> RequestDetailScreen(state.selected, state.timeline, state.staffAssignees, staffRole, role == "WARDEN" || adminRole, state.busy, vm::comment, vm::staffNote, { id, status, summary, assignee, pin -> vm.staffUpdate(id, status, summary, assignee, pin) }, vm::feedback, vm::reopen, { back() })
                Page.NOTIFICATIONS -> NotificationsScreen(state.notifications, vm::markRead, { back() }, vm::loadNotifications)
                Page.ANNOUNCEMENTS -> AnnouncementsScreen(state.announcements, { back() }, vm::loadServices)
                Page.HELP -> HelpScreen(state.contacts, state.faqs, { back() }, vm::loadHelp)
                Page.LEAVE -> LeaveScreen(state.leaves, staffRole, { page=Page.NEW_LEAVE }, { page=Page.LEAVE_REVIEW; vm.loadLeave() }, { back() }, vm::loadLeave)
                Page.NEW_LEAVE -> NewLeaveScreen({ departure, returns, destination, reason -> vm.createLeave(departure, returns, destination, reason); page=Page.LEAVE }) { page=Page.LEAVE }
                Page.ROOM -> RoomScreen(state.room, state.roomChanges, state.rooms, managerRole, { page=Page.ROOM_CHANGE }, { page=Page.ROOM_REVIEW; vm.loadRoom(); vm.loadStaff() }, vm::createRoom, vm::allocateBed, { back() })
                Page.ROOM_CHANGE -> RoomChangeForm({ reason, preference -> vm.requestRoomChange(reason, preference); page=Page.ROOM }) { page=Page.ROOM }
                Page.STAFF_HOME -> StaffHome(state.staff, state.profile!!, managerRole, { page=Page.STAFF_QUEUE; vm.loadRequests() }, { page=Page.LEAVE_REVIEW; vm.loadLeave() }, { page=Page.ROOM; vm.loadStaff() }, { page=Page.ADMIN_HOME }, vm::loadStaff)
                Page.STAFF_QUEUE -> RequestList(state.grievances, requestFilter, { requestFilter=it }, { id -> selectedRequestId=id; vm.openGrievance(id); page=Page.STAFF_DETAIL }, {}, vm::loadRequests, staff=true)
                Page.LEAVE_REVIEW -> LeaveReview(state.leaves, vm::decideLeave) { back() }
                Page.ROOM_REVIEW -> RoomReview(state.roomChanges, state.rooms, vm::decideRoomChange) { back() }
                Page.ADMIN_HOME -> AdminHome(adminRole, { page=Page.ADMIN_USERS; vm.loadAdminUsers() }, { page=Page.ADMIN_CATEGORIES; vm.loadServices() }, { page=Page.ADMIN_ANNOUNCEMENTS }, { page=Page.STAFF_QUEUE; vm.loadRequests() }, { page=Page.LEAVE_REVIEW; vm.loadLeave() }, { page=Page.ROOM; vm.loadStaff() }, { back() })
                Page.ADMIN_USERS -> AdminUsersScreen(state.adminUsers, vm::createAdminUser, vm::setUserActive) { back() }
                Page.ADMIN_CATEGORIES -> AdminCategoriesScreen(state.categories, vm::createService, vm::setServiceActive) { back() }
                Page.ADMIN_ANNOUNCEMENTS -> AdminAnnouncementScreen(vm::createAnnouncement) { back() }
                else -> Unit
            }
        }
    }
}

@Composable private fun HavenAuth(page: Page, busy: Boolean, error: String?, message:String?, onSso: () -> Unit, onSignIn:(String,String)->Unit, onReset:(String)->Unit, onResetConfirm:(String,String)->Unit, navigate:(Page)->Unit) {
    var email by remember { mutableStateOf("") }; var password by remember { mutableStateOf("") }; var resetToken by remember{mutableStateOf("")}; var confirmingReset by remember{mutableStateOf(false)}
    Box(Modifier.fillMaxSize().background(Cream)) {
        Column(Modifier.fillMaxWidth().align(Alignment.Center).padding(horizontal=26.dp), horizontalAlignment=Alignment.CenterHorizontally) {
            BrandMark(); Spacer(Modifier.height(22.dp)); Text(if(page==Page.RESET) "Reset your password" else "Welcome back", fontSize=27.sp, fontWeight=FontWeight.Bold, color=Ink)
            Text(if(page==Page.RESET) "We’ll email a secure reset link if the account exists." else "Your hostel, a little easier.", color=Muted, modifier=Modifier.padding(top=8.dp,bottom=24.dp))
            HavenField("Institutional email",email,{email=it}); if(page!=Page.RESET) HavenField("Password",password,{password=it},secret=true)
            if(page==Page.RESET&&confirmingReset){HavenField("Reset token from your email",resetToken,{resetToken=it});HavenField("New password",password,{password=it},secret=true)}
            if(error!=null) Text(error,color=Coral,modifier=Modifier.padding(6.dp))
            if(message!=null) Text(message,color=Forest,modifier=Modifier.padding(6.dp),fontSize=13.sp)
            Spacer(Modifier.height(8.dp)); HavenButton(if(page==Page.RESET&&confirmingReset) "Update password" else if(page==Page.RESET) "Send reset link" else "Sign in", busy) { if(page==Page.RESET){if(confirmingReset)onResetConfirm(resetToken,password)else onReset(email)}else onSignIn(email,password) }
            if(page==Page.SIGN_IN) { Spacer(Modifier.height(12.dp)); OutlinedButton(onClick=onSso, modifier=Modifier.fillMaxWidth().height(52.dp), shape=RoundedCornerShape(16.dp)) { Icon(Icons.Default.Domain,null); Spacer(Modifier.width(10.dp)); Text("Continue with your institution") }; TextButton(onClick={navigate(Page.RESET)}) { Text("Forgot password?") }; Text("Ask your hostel administrator to create your account.",color=Muted,fontSize=12.sp,modifier=Modifier.padding(top=8.dp)) }
            else if(page==Page.RESET&&!confirmingReset) { TextButton(onClick={confirmingReset=true}) { Text("I have a reset token") }; TextButton(onClick={navigate(Page.SIGN_IN)}) { Text("Back to sign in") } }
            else TextButton(onClick={navigate(Page.SIGN_IN)}) { Text("Back to sign in") }
            Spacer(Modifier.height(16.dp)); Text("Secure access for your campus community", color=Muted, fontSize=12.sp)
        }
    }
}

@Composable private fun ResidentHome(profile: ProfileDto, requests: List<GrievanceCache>, announcements: List<AnnouncementCache>, onOpen:(Page)->Unit, onRequest:(String)->Unit) {
    val open = requests.count { it.status !in listOf("RESOLVED","CLOSED","REJECTED") }
    LazyColumn(contentPadding=PaddingValues(start=20.dp,end=20.dp,top=18.dp,bottom=24.dp), verticalArrangement=Arrangement.spacedBy(16.dp)) {
        item { Row(verticalAlignment=Alignment.CenterVertically, modifier=Modifier.fillMaxWidth()) { Column(Modifier.weight(1f)) { Text("HAVEN  /  YOUR HOSTEL", color=Forest, fontSize=11.sp, fontWeight=FontWeight.Bold, letterSpacing=1.1.sp); Text("Good morning, ${profile.fullName.substringBefore(' ')}", color=Ink, fontSize=25.sp, fontWeight=FontWeight.Bold); Text("${profile.building ?: "Your building"} · Room ${profile.roomNumber ?: "—"}", color=Muted) }; IconButton(onClick={onOpen(Page.NOTIFICATIONS)}) { Icon(Icons.Default.NotificationsNone,"Notifications",tint=Forest) } } }
        item { Card(shape=RoundedCornerShape(24.dp), colors=CardDefaults.cardColors(containerColor=Forest)) { Column(Modifier.padding(20.dp)) { Row(verticalAlignment=Alignment.CenterVertically) { Column(Modifier.weight(1f)) { Text("Your space, taken care of.",color=Color.White,fontSize=20.sp,fontWeight=FontWeight.SemiBold); Text("Request help whenever you need it.",color=Mint,fontSize=13.sp,modifier=Modifier.padding(top=5.dp)) }; Icon(Icons.Default.HomeWork,null,tint=Mint,modifier=Modifier.size(38.dp)) }; Spacer(Modifier.height(20.dp)); Button(onClick={onOpen(Page.NEW_ISSUE)}, colors=ButtonDefaults.buttonColors(containerColor=Mint,contentColor=Forest), shape=RoundedCornerShape(14.dp), modifier=Modifier.fillMaxWidth()) { Icon(Icons.Default.Add,null); Spacer(Modifier.width(8.dp)); Text("Report an issue",fontWeight=FontWeight.Bold) } } } }
        item { Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) { MetricCard("Open requests",open.toString(),Icons.Default.Build,Modifier.weight(1f)); MetricCard("Need a hand?","Help desk",Icons.Default.SupportAgent,Modifier.weight(1f)){onOpen(Page.HELP)} } }
        item { SectionTitle("Quick access", "Everything you need") }
        item { Column(verticalArrangement=Arrangement.spacedBy(10.dp)) { ShortcutRow("My requests","Track progress and updates",Icons.Default.ConfirmationNumber){onOpen(Page.REQUESTS)}; ShortcutRow("Leave & outpass","Submit or check a request",Icons.Default.CalendarMonth){onOpen(Page.LEAVE)}; ShortcutRow("My room","Room details and change requests",Icons.Default.Bed){onOpen(Page.ROOM)} } }
        item { Row(verticalAlignment=Alignment.CenterVertically) { SectionTitle("Recent requests", "Your latest updates",Modifier.weight(1f)); TextButton(onClick={onOpen(Page.REQUESTS)}) { Text("See all") } } }
        if(requests.isEmpty()) item { EmptyCard("Nothing to follow up on", "Your requests and staff updates will appear here.", Icons.Default.Inbox) }
        else items(requests.take(3)) { r -> RequestCard(r.description.take(74),r.category,r.status,r.reference,r.createdAt) { onRequest(r.id) } }
        item { Row(verticalAlignment=Alignment.CenterVertically) { SectionTitle("From your hostel", "Announcements",Modifier.weight(1f)); TextButton(onClick={onOpen(Page.ANNOUNCEMENTS)}) { Text("See all") } } }
        item { Card(shape=RoundedCornerShape(20.dp),colors=CardDefaults.cardColors(containerColor=Paper)) { Column(Modifier.padding(18.dp)) { Text(announcements.firstOrNull()?.title?:"Stay in the loop",fontWeight=FontWeight.SemiBold,fontSize=16.sp); Text(announcements.firstOrNull()?.body?:"Notices and campus updates from your warden live here.",color=Muted,fontSize=13.sp,modifier=Modifier.padding(top=5.dp),maxLines=3); TextButton(onClick={onOpen(Page.ANNOUNCEMENTS)}) { Text("View announcements  →") } } } }
    }
}

@Composable private fun RequestList(rows: List<GrievanceCache>, filter:String, setFilter:(String)->Unit, open:(String)->Unit, new:()->Unit, refresh:()->Unit, staff:Boolean=false) {
    Column(Modifier.fillMaxSize()) { Header(if(staff) "Work queue" else "My requests", "Follow each request from report to resolution", if(staff) null else "New request", if(staff) null else new)
        Row(Modifier.fillMaxWidth().padding(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) { listOf("Active","Resolved","All").forEach { FilterChip(selected=filter==it,onClick={setFilter(it)},label={Text(it)}) } }
        if(rows.isEmpty()) Box(Modifier.fillMaxSize(),Alignment.Center) { EmptyCard(if(staff) "Your queue is clear" else "No requests yet",if(staff) "Assigned requests will appear here." else "When you report an issue, you can follow every update here.",Icons.Default.Inbox) }
        else LazyColumn(contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) { items(rows.filter { filter=="All" || if(filter=="Resolved") it.status in listOf("RESOLVED","CLOSED") else it.status !in listOf("RESOLVED","CLOSED","REJECTED") }) { RequestCard(it.description.take(74),it.category,it.status,it.reference,it.createdAt){open(it.id)} } }
    }
}

@Composable private fun NewIssueScreen(profile: ProfileDto, categories:List<ServiceCategoryDto>, busy:Boolean, create:(String,String,String,String,String,Uri?)->Unit, back:()->Unit) {
    var category by remember { mutableStateOf("") }; var description by remember { mutableStateOf("") }; var building by remember { mutableStateOf(profile.building.orEmpty()) }; var room by remember { mutableStateOf(profile.roomNumber.orEmpty()) }; var priority by remember { mutableStateOf("NORMAL") }; var photo by remember { mutableStateOf<Uri?>(null) }
    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { photo=it }
    Column(Modifier.fillMaxSize()) { Header("Report an issue","Tell us what needs attention", back=back); Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal=20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Text("What’s the issue?",fontWeight=FontWeight.SemiBold); if(categories.isEmpty()) Text("Service categories are loading. Try again in a moment.",color=Muted) else FlowRowChips(categories.map{it.name},category){category=it}
        HavenField("Describe what happened",description,{description=it},hint="Include the details that will help our team.",minLines=4)
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) { HavenField("Building",building,{building=it},Modifier.weight(1f)); HavenField("Room",room,{room=it},Modifier.weight(1f)) }
        Text("How urgent is it?",fontWeight=FontWeight.SemiBold); FlowRowChips(listOf("LOW","NORMAL","HIGH","URGENT"),priority){priority=it}
        OutlinedButton(onClick={pickPhoto.launch("image/*")},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp)) { Icon(Icons.Default.AddPhotoAlternate,null); Spacer(Modifier.width(8.dp)); Text(if(photo==null)"Add a photo (optional)" else "Photo attached") }
        Card(colors=CardDefaults.cardColors(containerColor=MintSoft),shape=RoundedCornerShape(16.dp)) { Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically) { Icon(Icons.Default.Lock,null,tint=Forest); Spacer(Modifier.width(10.dp)); Text("Your report is visible only to you and the team handling it.",fontSize=13.sp,color=Ink) } }
        HavenButton("Submit request",busy){ if(category.isNotBlank()&&description.isNotBlank()&&building.isNotBlank()&&room.isNotBlank()) create(category,description,building,room,priority,photo) }
        Text("For immediate danger, contact your hostel’s configured emergency contact. Haven does not provide emergency response.",color=Muted,fontSize=12.sp,modifier=Modifier.padding(bottom=24.dp))
    } }
}

@Composable private fun RequestDetailScreen(item:GrievanceDto?, timeline:List<GrievanceEventDto>, staffAssignees:List<StaffAssigneeDto>, staff:Boolean, canAssign:Boolean, busy:Boolean, comment:(String,String)->Unit, staffNote:(String,String)->Unit, update:(String,String,String,String?,String?)->Unit, feedback:(String,Int,String)->Unit, reopen:(String,String)->Unit, back:()->Unit) {
    if(item==null) { Box(Modifier.fillMaxSize(),Alignment.Center){CircularProgressIndicator(color=Forest)}; return }
    var reply by remember { mutableStateOf("") }; var resolution by remember { mutableStateOf("") }; var note by remember { mutableStateOf("") }; var assignee by remember { mutableStateOf("") }; var completionPin by remember(item.id) { mutableStateOf("") }; var rating by remember { mutableIntStateOf(5) }
    Column(Modifier.fillMaxSize()) { Header(item.reference,"${item.category} · ${item.building}, Room ${item.room}",back=back); LazyColumn(contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        item { Card(colors=CardDefaults.cardColors(containerColor=Paper),shape=RoundedCornerShape(20.dp)){Column(Modifier.padding(18.dp)){Row(verticalAlignment=Alignment.CenterVertically){Text(item.category,fontSize=18.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f));StatusBadge(item.status)}; Text(item.description,color=Ink,modifier=Modifier.padding(top=12.dp)); Text("Priority · ${item.priority}",color=Muted,fontSize=12.sp,modifier=Modifier.padding(top=12.dp))}} }
        item { Text("Progress",fontWeight=FontWeight.Bold,fontSize=18.sp); StatusTimeline(item.status,timeline) }
        items(timeline) { event -> if(event.message!=null && event.eventType!="STATUS") UpdateCard(if(event.eventType=="INTERNAL_NOTE") "Staff note" else "Update",event.message,event.createdAt,event.eventType=="INTERNAL_NOTE") }
        if(staff) item { Column(verticalArrangement=Arrangement.spacedBy(10.dp)){Text("Update request",fontWeight=FontWeight.Bold,fontSize=18.sp);val next=when(item.status.uppercase()){"SUBMITTED"->"ACKNOWLEDGED";"ACKNOWLEDGED","ASSIGNED","REOPENED"->"IN_PROGRESS";else->null};if(next!=null)HavenButton(if(next=="ACKNOWLEDGED")"Acknowledge request" else "Start work",busy){update(item.id,next,"",null,null)};if(item.status.uppercase() !in setOf("RESOLVED","CLOSED","REJECTED"))HavenField("Resolution summary",resolution,{resolution=it},hint="Required to resolve",minLines=2);if(item.status.equals("IN_PROGRESS",true))HavenButton("Mark resolved",busy){if(resolution.isNotBlank())update(item.id,"RESOLVED",resolution,null,null)};if(item.status.equals("RESOLVED",true)){HavenField("Student's 4-digit PIN",completionPin,{value->completionPin=value.filter{digit->digit.isDigit()}.take(4)},hint="Ask the student for their code",numeric=true);if(completionPin.length==4)HavenButton("Confirm PIN & close request",busy){update(item.id,"CLOSED","",null,completionPin)}else Text("The student must give you the PIN to close this request.",color=Muted,fontSize=13.sp)};if(canAssign && item.status.uppercase() !in setOf("RESOLVED","CLOSED","REJECTED")){if(staffAssignees.isNotEmpty()){FlowRowChips(staffAssignees.map{"${it.fullName} · ${it.email}"},staffAssignees.firstOrNull{it.id==assignee}?.let{"${it.fullName} · ${it.email}"}.orEmpty()){label->assignee=staffAssignees.first{"${it.fullName} · ${it.email}"==label}.id};if(assignee.isNotBlank()&&assignee!=item.assignedTo)HavenButton(if(item.assignedTo==null)"Assign to staff" else "Reassign to staff",busy){update(item.id,"ASSIGNED","",assignee,null)}else Text(if(assignee==item.assignedTo)"This request is already assigned to this staff member." else "Select a staff member above to assign this request.",color=Muted,fontSize=13.sp)}else Text("No active staff accounts are available to assign.",color=Muted,fontSize=13.sp)}
            if(canAssign && item.status.uppercase() in setOf("CLOSED","REJECTED")) Text("This request is ${item.status.lowercase()} and cannot be assigned. Choose an open request to add work to the staff queue.",color=Muted,fontSize=13.sp);HavenField("Internal note",note,{note=it},hint="Only staff can see this",minLines=2);OutlinedButton(onClick={if(note.isNotBlank())staffNote(item.id,note)},modifier=Modifier.fillMaxWidth()){Text("Add private note")};HavenField("Message to resident",reply,{reply=it});OutlinedButton(onClick={if(reply.isNotBlank())comment(item.id,reply)},modifier=Modifier.fillMaxWidth()){Text("Send update")}} }
        else { if(item.status.equals("RESOLVED",true)) item { Card(colors=CardDefaults.cardColors(containerColor=MintSoft),shape=RoundedCornerShape(16.dp)){Text("Staff marked this complete. Check Notifications for your 4-digit PIN and share it with staff to close the request.",Modifier.padding(15.dp),color=Ink,fontSize=13.sp)} }
            if(item.status in listOf("RESOLVED","CLOSED")) item { Column { Text("How did we do?",fontWeight=FontWeight.Bold); Row { (1..5).forEach { n -> IconButton(onClick={rating=n}) { Icon(Icons.Default.Star,null,tint=if(n<=rating) Amber else Line) } } }; HavenButton("Send feedback",false){feedback(item.id,rating,"")}; OutlinedButton(onClick={reopen(item.id,"The issue is still not resolved")},modifier=Modifier.fillMaxWidth()){Text("Reopen this request")} } }
            item { HavenField("Message your team",reply,{reply=it},hint="Ask a question or add useful detail"); OutlinedButton(onClick={if(reply.isNotBlank())comment(item.id,reply)},modifier=Modifier.fillMaxWidth()){Text("Send message")} }
        }
    } }
}

@Composable private fun ServicesScreen(categories:List<ServiceCategoryDto>, report:()->Unit, help:()->Unit, refresh:()->Unit) { Column { Header("Services","Everyday help for hostel life", "Report an issue",report); LazyColumn(contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) { if(categories.isEmpty()) item { EmptyCard("Services are loading","Check your connection and try again.",Icons.Default.WifiOff) }; items(categories){ c -> ServiceCard(c.name,c.description?:"Get help from your hostel team.",serviceIcon(c.name),report) }; item { ShortcutRow("Help & contacts","FAQs and hostel contacts",Icons.Default.SupportAgent,help) } } } }

@Composable private fun NotificationsScreen(rows: List<NotificationDto>, mark: (String) -> Unit, back: () -> Unit, refresh: () -> Unit) {
    Column {
        Header("Notifications", "The latest updates on your requests", back = back)
        if (rows.isEmpty()) {
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                EmptyCard("You’re all caught up", "We’ll let you know when something changes.", Icons.Default.NotificationsNone)
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(rows) { r ->
                    Card(Modifier.fillMaxWidth().clickable { mark(r.id) }, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = if (r.read) Paper else MintSoft)) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.Top) {
                            Icon(if (r.read) Icons.Default.NotificationsNone else Icons.Default.Notifications, null, tint = Forest)
                            Column(Modifier.padding(start = 12.dp)) {
                                Text(r.title, fontWeight = FontWeight.SemiBold)
                                Text(r.body, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
                                Text(r.createdAt.take(10), color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun AnnouncementsScreen(rows: List<AnnouncementCache>, back: () -> Unit, load: () -> Unit) {
    Column {
        Header("Announcements", "What’s happening around your hostel", back = back)
        if (rows.isEmpty()) {
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                EmptyCard("No new notices", "Your warden’s updates will appear here.", Icons.Default.Campaign)
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(rows) {
                    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = Paper)) {
                        Column(Modifier.padding(18.dp)) {
                            Text("HOSTEL NOTICE", fontSize = 10.sp, color = Forest, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                            Text(it.title, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 6.dp))
                            Text(it.body, color = Muted, modifier = Modifier.padding(top = 7.dp))
                            Text(it.publishAt.take(10), color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 12.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun HelpScreen(contacts:List<HostelContactDto>, faqs:List<HelpArticleDto>, back:()->Unit, load:()->Unit) {
    Column {
        Header("Help & contacts","Support from the people on campus",back=back)
        LazyColumn(contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            if (contacts.isEmpty() && faqs.isEmpty()) item {
                EmptyCard("Help is unavailable right now","Please try again when you’re back online.",Icons.Default.SupportAgent)
            }
            items(contacts) { c ->
                Card(shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=Paper)) {
                    Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically) {
                        Icon(if(c.emergency)Icons.Default.Emergency else Icons.Default.SupportAgent,null,tint=if(c.emergency)Coral else Forest)
                        Column(Modifier.weight(1f).padding(start=12.dp)) {
                            Text(c.name,fontWeight=FontWeight.SemiBold)
                            Text(c.department?:"Hostel support",color=Muted,fontSize=12.sp)
                            Text(c.officeHours?:"",color=Muted,fontSize=11.sp)
                        }
                        Text(c.phone,color=Forest,fontWeight=FontWeight.SemiBold)
                    }
                }
            }
            items(faqs) { faq ->
                Card(shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=Paper)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(faq.question,fontWeight=FontWeight.SemiBold)
                        Text(faq.answer,color=Muted,fontSize=13.sp,modifier=Modifier.padding(top=7.dp))
                    }
                }
            }
            item {
                Text("Emergency guidance is configured by your institution. Haven does not provide emergency response.",fontSize=12.sp,color=Muted)
            }
        }
    }
}

@Composable private fun LeaveScreen(rows:List<LeaveRequestDto>, staff:Boolean, create:()->Unit, review:()->Unit, back:()->Unit, refresh:()->Unit) {
    Column {
        Header(if(staff)"Leave requests" else "Leave & outpass", "Submit a request and follow its decision", action = if(staff)null else "New request", onAction = if(staff)null else create, back = back)
        if (staff) TextButton(onClick=review,modifier=Modifier.padding(start=18.dp)){Text("Review pending requests →")}
        if (rows.isEmpty()) {
            Box(Modifier.fillMaxSize(),Alignment.Center){EmptyCard("No leave requests","Your requests and approval details appear here.",Icons.Default.CalendarMonth)}
        } else {
            LazyColumn(contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                items(rows) { r ->
                    Card(shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=Paper)){
                        Column(Modifier.padding(16.dp)){
                            Row(verticalAlignment=Alignment.CenterVertically){
                                Text(r.destination,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f))
                                StatusBadge(r.status)
                            }
                            Text("${r.departureAt.take(16)}  →  ${r.returnAt.take(16)}",color=Muted,fontSize=12.sp,modifier=Modifier.padding(top=7.dp))
                            Text(r.reason,color=Ink,fontSize=13.sp,modifier=Modifier.padding(top=7.dp))
                            if (r.decisionReason!=null) Text("Decision: ${r.decisionReason}",color=Forest,fontSize=12.sp,modifier=Modifier.padding(top=8.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun NewLeaveScreen(create:(String,String,String,String)->Unit,back:()->Unit) { var departure by remember{mutableStateOf("")};var returns by remember{mutableStateOf("")};var destination by remember{mutableStateOf("")};var reason by remember{mutableStateOf("")}; Column(Modifier.fillMaxSize()){Header("New leave request","Share your plan for your approver",back=back);Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){HavenField("Departure · ISO date-time in UTC",departure,{departure=it},hint="2026-11-18T18:00:00Z");HavenField("Return · ISO date-time in UTC",returns,{returns=it},hint="2026-11-20T08:00:00Z");HavenField("Destination",destination,{destination=it});HavenField("Reason",reason,{reason=it},minLines=3);Card(colors=CardDefaults.cardColors(containerColor=MintSoft),shape=RoundedCornerShape(16.dp)){Text("Your hostel’s leave policy determines approval requirements and permitted times.",Modifier.padding(14.dp),fontSize=13.sp)};HavenButton("Submit leave request",false){if(departure.isNotBlank()&&returns.isNotBlank()&&destination.isNotBlank()&&reason.isNotBlank())create(departure,returns,destination,reason)} } } }

@Composable
private fun RoomScreen(
    room: MyRoomDto?, changes: List<RoomChangeDto>, rooms: List<RoomDto>, staff: Boolean,
    request: () -> Unit, review: () -> Unit, createRoom: (String, String, Int) -> Unit,
    allocate: (String, String, Int) -> Unit, back: () -> Unit
) {
    if (staff) {
        StaffRoomInventory(rooms, changes, review, createRoom, allocate, back)
        return
    }
    Column {
        Header("My room", "Your current room and requests", "Request a change", request, back)
        LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Forest)) {
                    Column(Modifier.padding(20.dp)) {
                        Icon(Icons.Default.Bed, null, tint = Mint, modifier = Modifier.size(32.dp))
                        Text(room?.building ?: "Room assignment", color = Mint, fontSize = 13.sp, modifier = Modifier.padding(top = 14.dp))
                        Text(room?.roomNumber ?: "Not assigned", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                        Text(if (room != null) "Bed ${room.bedNumber} · assigned ${room.assignedAt.take(10)}" else "Your room assignment will show here", color = Color.White.copy(alpha = .8f))
                    }
                }
            }
            item { HavenButton("Request a room change", false) { request() } }
            items(changes) { change ->
                Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Paper)) {
                    Column(Modifier.padding(16.dp)) {
                        Row { Text("Room change", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)); StatusBadge(change.status) }
                        Text(change.reason, color = Muted, fontSize = 13.sp, modifier = Modifier.padding(top = 7.dp))
                        change.decisionReason?.let { Text(it, color = Forest, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp)) }
                    }
                }
            }
        }
    }
}

@Composable private fun RoomChangeForm(create:(String,String)->Unit,back:()->Unit){var reason by remember{mutableStateOf("")};var preference by remember{mutableStateOf("")};Column(Modifier.fillMaxSize()){Header("Request a room change","Tell the warden what would work better",back=back);Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){HavenField("Reason for the change",reason,{reason=it},minLines=3);HavenField("Preferred room or building (optional)",preference,{preference=it});Text("Availability and hostel policy will be considered by your warden.",color=Muted,fontSize=13.sp);HavenButton("Send request",false){if(reason.isNotBlank())create(reason,preference)} } } }

@Composable private fun ProfileScreen(profile:ProfileDto,room:MyRoomDto?,resident:Boolean,manager:Boolean,openRoom:()->Unit,openLeave:()->Unit,help:()->Unit,notifications:()->Unit,signOut:()->Unit){Column{Header("Profile","Your Haven account");LazyColumn(contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){item{Card(shape=RoundedCornerShape(22.dp),colors=CardDefaults.cardColors(containerColor=Forest)){Row(Modifier.padding(20.dp),verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(54.dp).clip(CircleShape).background(Mint),Alignment.Center){Text(profile.fullName.take(1).uppercase(),fontSize=22.sp,fontWeight=FontWeight.Bold,color=Forest)};Column(Modifier.padding(start=14.dp)){Text(profile.fullName,color=Color.White,fontWeight=FontWeight.Bold,fontSize=18.sp);Text(profile.email,color=Mint,fontSize=13.sp);Text(profile.role.replace('_',' '),color=Color.White.copy(alpha=.75f),fontSize=11.sp,modifier=Modifier.padding(top=3.dp))}}}};if(resident||manager)item{ShortcutRow(if(resident)"My room" else "Room inventory", "${room?.building?:profile.building?:"Building"} · ${room?.roomNumber?:profile.roomNumber?:"Room"}",Icons.Default.Bed,openRoom)};if(resident)item{ShortcutRow("Leave & outpass","Your requests and decisions",Icons.Default.CalendarMonth,openLeave)};item{ShortcutRow("Notifications","Updates from your hostel",Icons.Default.NotificationsNone,notifications)};item{ShortcutRow("Help & contacts","Find support and answers",Icons.Default.SupportAgent,help)};item{OutlinedButton(onClick=signOut,modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp)){Icon(Icons.Default.Logout,null);Spacer(Modifier.width(8.dp));Text("Sign out")}}} } }

@Composable private fun StaffHome(summary:StaffSummaryDto?,profile:ProfileDto,manager:Boolean,queue:()->Unit,leave:()->Unit,rooms:()->Unit,admin:()->Unit,load:()->Unit){Column{Header("Good morning, ${profile.fullName.substringBefore(' ')}","Staff workspace · ${profile.role.lowercase()}");LazyColumn(contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){item{Text("Today at a glance",fontSize=20.sp,fontWeight=FontWeight.Bold)};item{Column(verticalArrangement=Arrangement.spacedBy(10.dp)){Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){MetricCard("Unassigned",summary?.unassigned?.toString()?:"—",Icons.Default.PersonSearch,Modifier.weight(1f),queue);MetricCard("Urgent",summary?.urgent?.toString()?:"—",Icons.Default.PriorityHigh,Modifier.weight(1f),queue)};Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){MetricCard("In progress",summary?.inProgress?.toString()?:"—",Icons.Default.Autorenew,Modifier.weight(1f),queue);MetricCard("Resolved",summary?.resolved?.toString()?:"—",Icons.Default.CheckCircle,Modifier.weight(1f),queue)}}};item{HavenButton("Open request queue", false) { queue() }};if(manager)item{ShortcutRow("Leave approvals","Review resident outpass requests",Icons.Default.CalendarMonth,leave)};if(manager)item{ShortcutRow("Room inventory & changes","Review availability and resident requests",Icons.Default.Bed,rooms)};if(profile.role.equals("ADMIN",true)||profile.role.equals("WARDEN",true)) item{ShortcutRow("Hostel management","People, services and notices",Icons.Default.Tune,admin)};item{Text("Prioritize urgent reports and keep residents updated at every step.",color=Muted,fontSize=13.sp)} } } }

@Composable
private fun LeaveReview(rows: List<LeaveRequestDto>, decide: (String, String, String) -> Unit, back: () -> Unit) {
    Column {
        Header("Leave approvals", "Review requests with a clear decision reason", back = back)
        if (rows.isEmpty()) {
            Box(Modifier.fillMaxSize(), Alignment.Center) {
                EmptyCard("All caught up", "Pending requests will appear here.", Icons.Default.TaskAlt)
            }
        } else {
            LazyColumn(contentPadding = PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                items(rows.filter { it.status == "PENDING" }) { r ->
                    var reason by remember { mutableStateOf("") }
                    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = Paper)) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(r.destination, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                            Text("${r.departureAt.take(16)} → ${r.returnAt.take(16)}", color = Muted)
                            Text(r.reason)
                            HavenField("Decision note", reason, { reason = it }, hint = "Required for rejection")
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { if (reason.isNotBlank()) decide(r.id, "REJECTED", reason) }, modifier = Modifier.weight(1f)) {
                                    Text("Decline")
                                }
                                HavenButton("Approve", false, Modifier.weight(1f)) {
                                    decide(r.id, "APPROVED", reason)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun RoomReview(changes:List<RoomChangeDto>,rooms:List<RoomDto>,decide:(String,RoomChangeDecision)->Unit,back:()->Unit) {
    Column {
        Header("Room change queue","Review reasons and respond with context",back=back)
        if (changes.none{it.status=="PENDING"}) {
            Box(Modifier.fillMaxSize(),Alignment.Center){EmptyCard("No room requests","Resident requests will appear here.",Icons.Default.Bed)}
        } else {
            LazyColumn(contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                items(changes.filter{it.status=="PENDING"}) { r ->
                    var reason by remember{mutableStateOf("")}
                    var selectedRoom by remember{mutableStateOf("")}
                    val available=rooms.filter{it.active&&it.available>0}
                    if (selectedRoom.isBlank()) selectedRoom=available.firstOrNull()?.id.orEmpty()
                    Card(shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=Paper)) {
                        Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                            Text("Room change request",fontWeight=FontWeight.Bold)
                            Text(r.reason)
                            r.preference?.let{Text("Preference · $it",color=Muted)}
                            if (available.isEmpty()) {
                                Text("No available rooms. Add capacity before approving.",color=Coral,fontSize=12.sp)
                            } else {
                                FlowRowChips(available.map{"${it.building} · ${it.roomNumber} (${it.available} free)"},available.firstOrNull{it.id==selectedRoom}?.let{"${it.building} · ${it.roomNumber} (${it.available} free)"}.orEmpty()){label: String ->selectedRoom=available.first{ "${it.building} · ${it.roomNumber} (${it.available} free)"==label }.id}
                            }
                            HavenField("Decision reason",reason,{reason=it})
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick={if(reason.isNotBlank())decide(r.id,RoomChangeDecision("REJECTED",reason))},modifier=Modifier.weight(1f)){Text("Decline")}
                                HavenButton("Approve",false,Modifier.weight(1f)){val room=available.firstOrNull{it.id==selectedRoom};if(room!=null&&reason.isNotBlank())decide(r.id,RoomChangeDecision("APPROVED",reason,room.id,(room.capacity-room.available+1).coerceAtLeast(1)))}
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun AdminHome(admin:Boolean,users:()->Unit,categories:()->Unit,announcements:()->Unit,queue:()->Unit,leave:()->Unit,rooms:()->Unit,back:()->Unit){Column{Header("Hostel management","Tools for warden and administrator",back=back);LazyColumn(contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){item{Card(shape=RoundedCornerShape(20.dp),colors=CardDefaults.cardColors(containerColor=Forest)){Column(Modifier.padding(20.dp)){Text("A clear view of hostel life",color=Color.White,fontSize=20.sp,fontWeight=FontWeight.Bold);Text("Requests, people and services in one place.",color=Mint,fontSize=13.sp,modifier=Modifier.padding(top=6.dp))}}};item{ShortcutRow("Requests & escalations","Monitor open and urgent issues",Icons.Default.ReportProblem,queue)};if(admin)item{ShortcutRow("People & access","Residents, staff and roles",Icons.Default.Groups,users)};item{ShortcutRow("Service categories","Configure the help directory",Icons.Default.Category,categories)};item{ShortcutRow("Announcements","Share a hostel-wide update",Icons.Default.Campaign,announcements)};item{ShortcutRow("Leave approvals","Review outpass requests",Icons.Default.CalendarMonth,leave)};item{ShortcutRow("Room inventory","Allocation and room changes",Icons.Default.Bed,rooms)};item{Text("Response and satisfaction metrics are available on the staff overview.",color=Muted,fontSize=12.sp)} } } }

@Composable private fun StaffRoomInventory(rooms:List<RoomDto>,changes:List<RoomChangeDto>,review:()->Unit,create:(String,String,Int)->Unit,allocate:(String,String,Int)->Unit,back:()->Unit){var building by remember{mutableStateOf("")};var roomNumber by remember{mutableStateOf("")};var capacity by remember{mutableStateOf("2")};var residentId by remember{mutableStateOf("")};var roomId by remember{mutableStateOf("")};var bedNumber by remember{mutableStateOf("1")};Column{Header("Room inventory","Availability and resident room changes","Review changes",review,back);LazyColumn(contentPadding=PaddingValues(horizontal=18.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){item{Card(shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=Paper)){Column(Modifier.padding(15.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){Text("Add a room",fontWeight=FontWeight.Bold);Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){HavenField("Building",building,{building=it},Modifier.weight(1f));HavenField("Room",roomNumber,{roomNumber=it},Modifier.weight(1f))};HavenField("Bed capacity",capacity,{capacity=it});HavenButton("Add room",false){capacity.toIntOrNull()?.let{count->if(building.isNotBlank()&&roomNumber.isNotBlank())create(building,roomNumber,count)}}}}};item{Text("Current availability",fontSize=18.sp,fontWeight=FontWeight.Bold)};items(rooms){r->Card(shape=RoundedCornerShape(16.dp),colors=CardDefaults.cardColors(containerColor=Paper)){Row(Modifier.padding(15.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text("${r.building} · ${r.roomNumber}",fontWeight=FontWeight.SemiBold);Text("${r.occupied} occupied · ${r.available} available of ${r.capacity}",fontSize=12.sp,color=Muted)};StatusBadge(if(r.active)"ACTIVE" else "INACTIVE")}}};item{Card(shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=Paper)){Column(Modifier.padding(15.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){Text("Assign a bed",fontWeight=FontWeight.Bold);HavenField("Resident account ID",residentId,{residentId=it},hint="Find the ID in People & access");FlowRowChips(rooms.filter{it.active&&it.available>0}.map{"${it.building} · ${it.roomNumber} (${it.available} free)"},rooms.firstOrNull{it.id==roomId}?.let{"${it.building} · ${it.roomNumber} (${it.available} free)"}.orEmpty()){label: String ->roomId=rooms.first{ "${it.building} · ${it.roomNumber} (${it.available} free)"==label }.id};HavenField("Bed number",bedNumber,{bedNumber=it});HavenButton("Assign bed",false){val candidate=rooms.firstOrNull{it.id==roomId};val bed=bedNumber.toIntOrNull();if(candidate!=null&&candidate.available>0&&residentId.isNotBlank()&&bed!=null)allocate(residentId,candidate.id,bed)}}}}} } }

@Composable private fun AdminUsersScreen(users:List<AdminUserDto>,create:(String,String,String,String)->Unit,setActive:(String,Boolean)->Unit,back:()->Unit){
    val context = LocalContext.current
    var showCreate by remember{mutableStateOf(false)};var name by remember{mutableStateOf("")};var email by remember{mutableStateOf("")};var password by remember{mutableStateOf("")};var role by remember{mutableStateOf("STUDENT")}
    Column {
        Header("People & access","Create accounts and manage account status","Add user",{showCreate=true},back)
        if(showCreate) Column(Modifier.padding(horizontal=18.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            HavenField("Full name",name,{name=it});HavenField("Email",email,{email=it});HavenField("Temporary password · 12+ characters",password,{password=it},secret=true)
            FlowRowChips(listOf("STUDENT","STAFF","WARDEN","ADMIN"),role){role=it}
            HavenButton("Create account",false){if(name.isNotBlank()&&email.isNotBlank()&&password.length>=12){create(name,email,password,role);showCreate=false;name="";email="";password=""}}
        }
        if(users.isEmpty()&&!showCreate) Box(Modifier.fillMaxSize(),Alignment.Center){EmptyCard("No accounts loaded","Try again when the admin service is available.",Icons.Default.Groups)}
        else LazyColumn(contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            items(users){u->
                Card(shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=Paper)) {
                    Row(Modifier.padding(15.dp),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(u.fullName,fontWeight=FontWeight.SemiBold);Text(u.email,color=Muted,fontSize=12.sp)
                            Text("${u.role} · ${u.building?:"No building"} ${u.roomNumber?:""}",color=Muted,fontSize=11.sp,modifier=Modifier.padding(top=4.dp))
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Text("ID ${u.id}",color=Forest,fontSize=10.sp,modifier=Modifier.weight(1f))
                                IconButton(onClick={
                                    val clipboard=context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Account ID",u.id))
                                    Toast.makeText(context,"Account ID copied",Toast.LENGTH_SHORT).show()
                                }) { Icon(Icons.Default.ContentCopy,"Copy account ID",tint=Forest) }
                            }
                        }
                        Switch(checked=u.active,onCheckedChange={setActive(u.id,it)})
                    }
                }
            }
        }
    }
}

@Composable private fun AdminCategoriesScreen(categories:List<ServiceCategoryDto>,create:(String,String)->Unit,setActive:(String,Boolean)->Unit,back:()->Unit){var name by remember{mutableStateOf("")};var description by remember{mutableStateOf("")};Column{Header("Service categories","Choose the services residents can report",back=back);LazyColumn(contentPadding=PaddingValues(horizontal=18.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){item{Card(shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=Paper)){Column(Modifier.padding(15.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){Text("Add a category",fontWeight=FontWeight.Bold);HavenField("Name",name,{name=it});HavenField("Description (optional)",description,{description=it});HavenButton("Add service",false){if(name.isNotBlank()){create(name,description);name="";description=""}}}}};items(categories){c->Card(shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=Paper)){Row(Modifier.padding(15.dp),verticalAlignment=Alignment.CenterVertically){Column(Modifier.weight(1f)){Text(c.name,fontWeight=FontWeight.SemiBold);Text(c.description?:"",fontSize=12.sp,color=Muted)};Switch(checked=c.active,onCheckedChange={setActive(c.id,it)})}}} } } }

@Composable private fun AdminAnnouncementScreen(publish:(String,String)->Unit,back:()->Unit){var title by remember{mutableStateOf("")};var body by remember{mutableStateOf("")};Column(Modifier.fillMaxSize()){Header("New announcement","Share an update with your hostel",back=back);Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){HavenField("Headline",title,{title=it});HavenField("Announcement",body,{body=it},minLines=6,hint="Write a clear update for residents");Card(colors=CardDefaults.cardColors(containerColor=MintSoft),shape=RoundedCornerShape(16.dp)){Text("Publishing sends this notice to all residents. Avoid including private resident information.",Modifier.padding(14.dp),fontSize=13.sp)};HavenButton("Publish announcement",false){if(title.isNotBlank()&&body.isNotBlank())publish(title,body)} } } }

@Composable private fun AdminPlaceholder(title:String,description:String,back:()->Unit){Column{Header(title,description,back=back);Box(Modifier.fillMaxSize(),Alignment.Center){EmptyCard("Management tools","This area will be available when its admin API is connected.",Icons.Default.Tune)} } }

@Composable private fun Header(title:String,subtitle:String,action:String?=null,onAction:(()->Unit)?=null,back:(()->Unit)?=null){Row(Modifier.fillMaxWidth().padding(start=8.dp,end=18.dp,top=10.dp,bottom=14.dp),verticalAlignment=Alignment.CenterVertically){if(back!=null)IconButton(onClick=back){Icon(Icons.Default.ArrowBack,"Back",tint=Ink)};Column(Modifier.weight(1f).padding(start=if(back==null)12.dp else 0.dp)){Text(title,fontSize=23.sp,fontWeight=FontWeight.Bold,color=Ink);Text(subtitle,fontSize=12.sp,color=Muted,modifier=Modifier.padding(top=3.dp))};if(action!=null&&onAction!=null)TextButton(onClick=onAction){Text(action,fontSize=12.sp,color=Forest)} } }
@Composable private fun HavenField(label:String,value:String,onValue:(String)->Unit,modifier:Modifier=Modifier,hint:String="",secret:Boolean=false,minLines:Int=1,numeric:Boolean=false){Column(modifier){Text(label,fontSize=12.sp,fontWeight=FontWeight.SemiBold,color=Ink,modifier=Modifier.padding(bottom=6.dp));OutlinedTextField(value=value,onValueChange=onValue,placeholder={if(hint.isNotBlank())Text(hint,fontSize=13.sp)},modifier=Modifier.fillMaxWidth(),shape=RoundedCornerShape(14.dp),singleLine=minLines==1,minLines=minLines,keyboardOptions=KeyboardOptions(keyboardType=if(numeric)KeyboardType.Number else KeyboardType.Text),visualTransformation=if(secret)PasswordVisualTransformation()else androidx.compose.ui.text.input.VisualTransformation.None,colors=OutlinedTextFieldDefaults.colors(focusedBorderColor=Forest,unfocusedBorderColor=Line,focusedContainerColor=Paper,unfocusedContainerColor=Paper))} }
@Composable private fun HavenButton(label:String,busy:Boolean,modifier:Modifier=Modifier,onClick:()->Unit){Button(onClick=onClick,modifier=modifier.fillMaxWidth().height(52.dp),enabled=!busy,shape=RoundedCornerShape(15.dp),colors=ButtonDefaults.buttonColors(containerColor=Forest,contentColor=Color.White)){if(busy)CircularProgressIndicator(Modifier.size(20.dp),color=Color.White,strokeWidth=2.dp)else Text(label,fontWeight=FontWeight.SemiBold)} }
@Composable private fun BrandMark(){Row(verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(Forest),Alignment.Center){Icon(Icons.Default.HomeWork,null,tint=Mint,modifier=Modifier.size(27.dp))};Text("haven",fontSize=25.sp,fontWeight=FontWeight.Bold,color=Forest,modifier=Modifier.padding(start=10.dp))} }
@Composable private fun InlineNotice(text:String,error:Boolean,dismiss:()->Unit){Row(Modifier.fillMaxWidth().background(if(error)Color(0xFFFFE7E0) else MintSoft).clickable(onClick=dismiss).padding(horizontal=16.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically){Icon(if(error)Icons.Default.ErrorOutline else Icons.Default.CheckCircle,null,tint=if(error)Coral else Forest,modifier=Modifier.size(18.dp));Text(text,Modifier.weight(1f).padding(start=8.dp),fontSize=12.sp,color=Ink);Icon(Icons.Default.Close,null,tint=Muted,modifier=Modifier.size(16.dp))} }
@Composable private fun SectionTitle(title:String,caption:String,modifier:Modifier=Modifier){Column(modifier){Text(title,fontSize=18.sp,fontWeight=FontWeight.Bold,color=Ink);Text(caption,fontSize=12.sp,color=Muted)} }
@Composable private fun MetricCard(label:String,value:String,icon:androidx.compose.ui.graphics.vector.ImageVector,modifier:Modifier=Modifier,onClick:(()->Unit)?=null){val m=if(onClick!=null)modifier.clickable(onClick=onClick)else modifier;Card(m,shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=Paper)){Column(Modifier.padding(14.dp)){Icon(icon,null,tint=Forest,modifier=Modifier.size(19.dp));Text(value,fontSize=20.sp,fontWeight=FontWeight.Bold,color=Ink,modifier=Modifier.padding(top=8.dp));Text(label,fontSize=11.sp,color=Muted,modifier=Modifier.padding(top=2.dp))}} }
@Composable private fun ShortcutRow(title:String,caption:String,icon:androidx.compose.ui.graphics.vector.ImageVector,onClick:()->Unit){Card(Modifier.fillMaxWidth().clickable(onClick=onClick),shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=Paper)){Row(Modifier.padding(15.dp),verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(42.dp).clip(RoundedCornerShape(13.dp)).background(MintSoft),Alignment.Center){Icon(icon,null,tint=Forest)};Column(Modifier.weight(1f).padding(start=12.dp)){Text(title,fontWeight=FontWeight.SemiBold,color=Ink);Text(caption,fontSize=12.sp,color=Muted,modifier=Modifier.padding(top=3.dp))};Icon(Icons.Default.ChevronRight,null,tint=Muted)} } }
@Composable private fun RequestCard(title:String,category:String,status:String,reference:String,date:String,onClick:()->Unit){Card(Modifier.fillMaxWidth().clickable(onClick=onClick),shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=Paper)){Column(Modifier.padding(16.dp)){Row(verticalAlignment=Alignment.CenterVertically){Text(category,fontSize=10.sp,color=Forest,fontWeight=FontWeight.Bold,letterSpacing=.8.sp,modifier=Modifier.weight(1f));StatusBadge(status)};Text(title,fontWeight=FontWeight.SemiBold,fontSize=15.sp,modifier=Modifier.padding(top=8.dp));Row(Modifier.padding(top=10.dp),verticalAlignment=Alignment.CenterVertically){Text(reference,color=Muted,fontSize=11.sp,modifier=Modifier.weight(1f));Text(date.take(10),color=Muted,fontSize=11.sp)} } } }
@Composable private fun StatusBadge(status:String){val color=when(status.uppercase()){"RESOLVED","CLOSED","APPROVED"->Success;"URGENT","REJECTED"->Coral;"IN_PROGRESS","ASSIGNED","ACKNOWLEDGED"->Color(0xFF9A6B20);else->Forest};Surface(color=color.copy(alpha=.12f),shape=RoundedCornerShape(9.dp)){Text(status.replace('_',' ').lowercase().replaceFirstChar{it.uppercase()},Modifier.padding(horizontal=9.dp,vertical=5.dp),color=color,fontWeight=FontWeight.SemiBold,fontSize=10.sp)} }
@Composable private fun ServiceCard(title:String,desc:String,icon:androidx.compose.ui.graphics.vector.ImageVector,click:()->Unit){Card(Modifier.fillMaxWidth().clickable(onClick=click),shape=RoundedCornerShape(18.dp),colors=CardDefaults.cardColors(containerColor=Paper)){Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(MintSoft),Alignment.Center){Icon(icon,null,tint=Forest)};Column(Modifier.weight(1f).padding(start=12.dp)){Text(title,fontWeight=FontWeight.SemiBold);Text(desc,color=Muted,fontSize=12.sp,maxLines=2)};Icon(Icons.Default.ChevronRight,null,tint=Muted)} } }
@Composable private fun UpdateCard(title:String,body:String,date:String,private:Boolean){Card(shape=RoundedCornerShape(16.dp),colors=CardDefaults.cardColors(containerColor=if(private)MintSoft else Paper)){Column(Modifier.padding(15.dp)){Text(title,fontWeight=FontWeight.SemiBold,fontSize=13.sp);Text(body,color=Ink,fontSize=13.sp,modifier=Modifier.padding(top=5.dp));Text(date.take(16),color=Muted,fontSize=10.sp,modifier=Modifier.padding(top=8.dp))}} }
@Composable private fun StatusTimeline(status:String,events:List<GrievanceEventDto>){val steps=listOf("SUBMITTED","ACKNOWLEDGED","ASSIGNED","IN_PROGRESS","RESOLVED","CLOSED");val active=steps.indexOf(status.uppercase()).coerceAtLeast(0);Column(Modifier.fillMaxWidth().padding(vertical=6.dp)){steps.forEachIndexed{index,step->Row(verticalAlignment=Alignment.CenterVertically){Box(Modifier.size(22.dp).clip(CircleShape).background(if(index<=active)Forest else Line),Alignment.Center){if(index<=active)Icon(Icons.Default.Check,null,tint=Color.White,modifier=Modifier.size(14.dp))else Text("${index+1}",fontSize=10.sp,color=Muted)};Text(step.replace('_',' ').lowercase().replaceFirstChar{it.uppercase()},Modifier.padding(start=10.dp).weight(1f),fontWeight=if(index==active)FontWeight.Bold else FontWeight.Normal,color=if(index<=active)Ink else Muted,fontSize=13.sp);if(index==active)Text("Current",fontSize=10.sp,color=Forest)};if(index<steps.lastIndex)Box(Modifier.padding(start=10.dp).width(2.dp).height(12.dp).background(if(index<active)Forest else Line))}} }
@Composable private fun EmptyCard(title:String,body:String,icon:androidx.compose.ui.graphics.vector.ImageVector){Card(shape=RoundedCornerShape(20.dp),colors=CardDefaults.cardColors(containerColor=Paper)){Column(Modifier.fillMaxWidth().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally){Icon(icon,null,tint=Forest,modifier=Modifier.size(32.dp));Text(title,fontSize=16.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.padding(top=12.dp));Text(body,color=Muted,fontSize=13.sp,modifier=Modifier.padding(top=6.dp))}} }
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FlowRowChips(options: List<String>, selected: String, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { item ->
            FilterChip(
                selected = selected == item,
                onClick = { onSelect(item) },
                label = { Text(item.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }) }
            )
        }
    }
}

private fun serviceIcon(name: String) = when (name.lowercase()) {
    in listOf("plumbing", "water") -> Icons.Default.WaterDrop
    in listOf("electrical", "electricity") -> Icons.Default.Bolt
    in listOf("internet", "wifi") -> Icons.Default.Wifi
    in listOf("cleaning", "housekeeping") -> Icons.Default.CleaningServices
    in listOf("safety", "security") -> Icons.Default.Security
    else -> Icons.Default.Handyman
}
