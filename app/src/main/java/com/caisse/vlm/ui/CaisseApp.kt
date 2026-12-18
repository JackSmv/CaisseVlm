package com.caisse.vlm.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.CallMade
import androidx.compose.material.icons.automirrored.outlined.CallReceived
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.caisse.vlm.R
import com.caisse.vlm.data.HistoryEntity
import com.caisse.vlm.data.MovementType
import com.caisse.vlm.data.Period
import com.caisse.vlm.data.ViewFilter
import com.caisse.vlm.ui.components.PageBackground
import com.caisse.vlm.ui.components.movementColor
import com.caisse.vlm.ui.edit.EditMovementScreen
import com.caisse.vlm.ui.history.HistoryScreen
import com.caisse.vlm.ui.home.HomeScreen
import com.caisse.vlm.ui.journal.JournalScreen
import com.caisse.vlm.ui.manage.ClassificationsScreen
import com.caisse.vlm.ui.manage.EventsScreen
import com.caisse.vlm.ui.simulation.SimulationScreen
import com.caisse.vlm.ui.simulation.SimulationsScreen
import com.caisse.vlm.ui.report.ReportScreen
import com.caisse.vlm.ui.settings.SettingsScreen
import com.caisse.vlm.ui.theme.Cash

private enum class Tab(val route: String, @StringRes val label: Int, val icon: ImageVector) {
    HOME("home", R.string.tab_home, Icons.Outlined.Home),
    JOURNAL("journal", R.string.tab_journal, Icons.AutoMirrored.Outlined.ReceiptLong),
    REPORT("report", R.string.tab_report, Icons.Outlined.Insights),
    SETTINGS("settings", R.string.tab_settings, Icons.Outlined.Settings),
}

/** A journal opened from a report line, a classification…: its own filter, the shared one is left alone. */
data class JournalRequest(val view: ViewFilter, val type: MovementType? = null)

/** Navigation between the screens. */
class Nav(private val nav: NavHostController) {
    fun newMovement(type: MovementType) = nav.navigate("edit?id=0&type=${type.name}")
    fun editMovement(id: Long) = nav.navigate("edit?id=$id")

    fun journal(view: ViewFilter, type: MovementType? = null) = nav.navigate(
        "journal_filtered?period=${view.period.encode()}&cls=${view.classificationId ?: 0}" +
            "&event=${view.eventId ?: 0}&type=${type?.name.orEmpty()}"
    )

    fun classifications() = nav.navigate("classifications")
    fun events() = nav.navigate("events")
    fun simulations() = nav.navigate("simulations")
    fun simulation(id: String) = nav.navigate("simulation/$id")

    /** Changes of everything, of one kind ([entity]) or of one item ([uid], shown as [title]). */
    fun history(entity: HistoryEntity? = null, uid: String? = null, title: String? = null) = nav.navigate(
        "history?entity=${entity?.name.orEmpty()}&uid=${android.net.Uri.encode(uid.orEmpty())}" +
            "&title=${android.net.Uri.encode(title.orEmpty())}"
    )
    fun back() = nav.popBackStack()
}

@Composable
fun CaisseApp() {
    val navController = rememberNavController()
    val nav = remember(navController) { Nav(navController) }
    val backStack by navController.currentBackStackEntryAsState()
    val route = backStack?.destination?.route
    val topLevel = Tab.entries.any { it.route == route }
    var adding by remember { mutableStateOf(false) }

    PageBackground {
        Column(Modifier.fillMaxSize()) {
            NavHost(
                navController, startDestination = Tab.HOME.route,
                modifier = Modifier.weight(1f).statusBarsPadding(),
            ) {
                composable(Tab.HOME.route) { HomeScreen(nav) }
                composable(Tab.JOURNAL.route) { JournalScreen(nav, request = null) }
                composable(
                    "journal_filtered?period={period}&cls={cls}&event={event}&type={type}",
                    arguments = listOf(
                        navArgument("period") { type = NavType.StringType; defaultValue = "all" },
                        navArgument("cls") { type = NavType.LongType; defaultValue = 0L },
                        navArgument("event") { type = NavType.LongType; defaultValue = 0L },
                        navArgument("type") { type = NavType.StringType; defaultValue = "" },
                    ),
                ) { entry ->
                    val args = entry.arguments
                    val request = JournalRequest(
                        ViewFilter(
                            period = Period.decode(args?.getString("period")),
                            classificationId = args?.getLong("cls")?.takeIf { it != 0L },
                            eventId = args?.getLong("event")?.takeIf { it != 0L },
                        ),
                        type = args?.getString("type")?.let { t -> MovementType.entries.firstOrNull { it.name == t } },
                    )
                    JournalScreen(nav, request = request)
                }
                composable(Tab.REPORT.route) { ReportScreen(nav) }
                composable(Tab.SETTINGS.route) { SettingsScreen(nav) }
                composable(
                    "edit?id={id}&type={type}",
                    arguments = listOf(
                        navArgument("id") { type = NavType.LongType; defaultValue = 0L },
                        navArgument("type") { type = NavType.StringType; defaultValue = MovementType.IN.name },
                    ),
                ) { entry ->
                    EditMovementScreen(
                        nav,
                        movementId = entry.arguments?.getLong("id") ?: 0L,
                        initialType = MovementType.entries.firstOrNull { it.name == entry.arguments?.getString("type") }
                            ?: MovementType.IN,
                    )
                }
                composable("classifications") { ClassificationsScreen(nav) }
                composable("events") { EventsScreen(nav) }
                composable("simulations") { SimulationsScreen(nav) }
                composable("simulation/{id}") { entry -> SimulationScreen(nav, entry.arguments?.getString("id").orEmpty()) }
                composable(
                    "history?entity={entity}&uid={uid}&title={title}",
                    arguments = listOf("entity", "uid", "title").map { name ->
                        navArgument(name) { type = NavType.StringType; defaultValue = "" }
                    },
                ) { entry ->
                    val args = entry.arguments
                    HistoryScreen(
                        nav,
                        entity = HistoryEntity.entries.firstOrNull { it.name == args?.getString("entity") },
                        uid = args?.getString("uid")?.takeIf { it.isNotEmpty() },
                        itemTitle = args?.getString("title")?.takeIf { it.isNotEmpty() },
                    )
                }
            }
            if (topLevel) {
                BottomBar(
                    current = route,
                    onSelect = { tab ->
                        navController.navigate(tab.route) {
                            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    onAdd = { adding = true },
                )
            } else {
                Spacer(Modifier.navigationBarsPadding())
            }
        }
    }

    if (adding) AddSheet(onDismiss = { adding = false }) { type -> adding = false; nav.newMovement(type) }
}

/** Floating bar: two tabs on each side of the big "+" button. */
@Composable
private fun BottomBar(current: String?, onSelect: (Tab) -> Unit, onAdd: () -> Unit) {
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth().height(68.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TabItem(Tab.HOME, current, onSelect, Modifier.weight(1f))
                TabItem(Tab.JOURNAL, current, onSelect, Modifier.weight(1f))
                Spacer(Modifier.width(72.dp))
                TabItem(Tab.REPORT, current, onSelect, Modifier.weight(1f))
                TabItem(Tab.SETTINGS, current, onSelect, Modifier.weight(1f))
            }
        }
        val accent = Cash.colors.accent
        Box(
            Modifier.align(Alignment.TopCenter).offset(y = (-14).dp).size(64.dp)
                .shadow(10.dp, CircleShape, ambientColor = accent, spotColor = accent)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(accent.copy(alpha = 0.85f), accent)))
                .clickable(onClick = onAdd),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Outlined.Add, stringResource(R.string.new_movement), tint = Cash.colors.onAccent, modifier = Modifier.size(32.dp))
        }
    }
}

@Composable
private fun TabItem(tab: Tab, current: String?, onSelect: (Tab) -> Unit, modifier: Modifier) {
    val selected = current == tab.route
    val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier.clip(RoundedCornerShape(20.dp)).clickable { onSelect(tab) }.padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.clip(RoundedCornerShape(50))
                .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 3.dp)
        ) { Icon(tab.icon, null, tint = color, modifier = Modifier.size(22.dp)) }
        Text(
            stringResource(tab.label), style = MaterialTheme.typography.labelSmall, color = color, maxLines = 1,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        )
    }
}

/** What to record: income, expense, or a balance carried over. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddSheet(onDismiss: () -> Unit, onPick: (MovementType) -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).navigationBarsPadding().padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.what_to_record), style = MaterialTheme.typography.titleLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AddChoice(MovementType.IN, Icons.AutoMirrored.Outlined.CallReceived, R.string.add_income, R.string.add_income_hint,
                    Modifier.weight(1f), onPick)
                AddChoice(MovementType.OUT, Icons.AutoMirrored.Outlined.CallMade, R.string.add_expense, R.string.add_expense_hint,
                    Modifier.weight(1f), onPick)
            }
            Surface(
                onClick = { onPick(MovementType.OPENING) },
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.AccountBalanceWallet, null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(stringResource(R.string.type_opening), fontWeight = FontWeight.SemiBold)
                        Text(stringResource(R.string.add_opening_hint), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun AddChoice(
    type: MovementType, icon: ImageVector, @StringRes title: Int, @StringRes hint: Int,
    modifier: Modifier, onPick: (MovementType) -> Unit,
) {
    val color = movementColor(type)
    Surface(onClick = { onPick(type) }, shape = RoundedCornerShape(24.dp), color = color.copy(alpha = 0.1f), modifier = modifier) {
        Column(Modifier.padding(18.dp)) {
            Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(color), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Color.White)
            }
            Spacer(Modifier.height(12.dp))
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = color)
            Text(stringResource(hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
