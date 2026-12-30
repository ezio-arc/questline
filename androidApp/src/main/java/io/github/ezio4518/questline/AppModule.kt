package io.github.ezio4518.questline

import android.content.Context
import android.os.Build
import io.github.ezio4518.questline.core.analytics.Analytics
import io.github.ezio4518.questline.core.analytics.AnalyticsTracker
import io.github.ezio4518.questline.core.analytics.PermissionAnswers
import io.github.ezio4518.questline.core.connect.ConnectionStore
import io.github.ezio4518.questline.core.connect.Web
import io.github.ezio4518.questline.core.connect.connectors
import io.github.ezio4518.questline.core.data.Backup
import io.github.ezio4518.questline.core.data.CalendarFeed
import io.github.ezio4518.questline.core.data.Connections
import io.github.ezio4518.questline.core.data.DeviceEraser
import io.github.ezio4518.questline.core.data.NoticeCare
import io.github.ezio4518.questline.core.data.OwnChanges
import io.github.ezio4518.questline.core.data.PanelCare
import io.github.ezio4518.questline.core.data.PhoneCalendar
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.RemoteStops
import io.github.ezio4518.questline.core.data.StopSource
import io.github.ezio4518.questline.core.data.Storage
import io.github.ezio4518.questline.core.data.Surface
import io.github.ezio4518.questline.core.data.TitlesIfAllowed
import io.github.ezio4518.questline.core.data.openSettingsRepository
import io.github.ezio4518.questline.core.data.openStorage
import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.notices.AlarmClock
import io.github.ezio4518.questline.core.notices.AppInFront
import io.github.ezio4518.questline.core.notices.DeviceClock
import io.github.ezio4518.questline.core.notices.NoticeEngine
import io.github.ezio4518.questline.core.notices.NoticeLogStore
import io.github.ezio4518.questline.core.notices.NoticeReports
import io.github.ezio4518.questline.core.notices.Notifier
import io.github.ezio4518.questline.core.notices.PhoneOutlets
import io.github.ezio4518.questline.core.rules.TitleWriter
import io.github.ezio4518.questline.core.sync.Account
import io.github.ezio4518.questline.core.sync.SessionStore
import io.github.ezio4518.questline.core.sync.Supabase
import io.github.ezio4518.questline.core.sync.SupabaseSyncClient
import io.github.ezio4518.questline.core.sync.SyncEngine
import io.github.ezio4518.questline.core.sync.nameOfSession
import io.github.ezio4518.questline.core.sync.questlineServer
import io.github.ezio4518.questline.feature.components.theme.hasWallpaperColors
import io.github.ezio4518.questline.feature.details.DetailsViewModel
import io.github.ezio4518.questline.feature.inbox.InboxViewModel
import io.github.ezio4518.questline.feature.onboarding.OnboardingViewModel
import io.github.ezio4518.questline.feature.onboarding.PhoneCare
import io.github.ezio4518.questline.feature.prompts.PromptsViewModel
import io.github.ezio4518.questline.feature.rituals.CatchUpViewModel
import io.github.ezio4518.questline.feature.rituals.LockInViewModel
import io.github.ezio4518.questline.feature.rituals.MissedDays
import io.github.ezio4518.questline.feature.rituals.OpenRitual
import io.github.ezio4518.questline.feature.rituals.WrapUpViewModel
import io.github.ezio4518.questline.feature.settings.AboutApp
import io.github.ezio4518.questline.feature.settings.AccountViewModel
import io.github.ezio4518.questline.feature.settings.ConnectionsViewModel
import io.github.ezio4518.questline.feature.settings.ExportSource
import io.github.ezio4518.questline.feature.settings.SettingsViewModel
import io.github.ezio4518.questline.feature.today.TodayViewModel
import io.github.ezio4518.questline.feature.upcoming.UpcomingViewModel
import io.github.ezio4518.questline.feature.vault.VaultViewModel
import io.github.ezio4518.questline.logging.CrashReports
import io.github.ezio4518.questline.logging.LocalStops
import io.github.ezio4518.questline.logging.LogcatAnalytics
import io.github.ezio4518.questline.logging.LogcatLogger
import io.github.ezio4518.questline.logging.PostHogAnalytics
import io.github.ezio4518.questline.logging.PostHogStops
import io.github.ezio4518.questline.logging.ScreenRecording
import io.github.ezio4518.questline.logging.postHogClient
import io.github.ezio4518.questline.panel.PanelCareOnPhone
import io.github.ezio4518.questline.panel.PanelLinks
import io.github.ezio4518.questline.panel.PanelService
import io.github.ezio4518.questline.system.AppOnScreen
import io.github.ezio4518.questline.system.CalendarOnPhone
import io.github.ezio4518.questline.system.ClockOnPhone
import io.github.ezio4518.questline.system.NoticeCareOnPhone
import io.github.ezio4518.questline.system.NoticeLinks
import io.github.ezio4518.questline.system.PhoneNotifier
import io.github.ezio4518.questline.system.StoredConnections
import io.github.ezio4518.questline.system.StoredNoticeLog
import io.github.ezio4518.questline.system.StoredSession
import io.github.ezio4518.questline.system.SystemAlarm
import io.github.ezio4518.questline.system.TimeInSleep
import io.github.ezio4518.questline.system.TitlesOnPhone
import io.github.ezio4518.questline.update.ReleaseFeed
import io.github.ezio4518.questline.update.updatesOnAndroid
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.bind
import org.koin.dsl.module

/** Who gets what. Each `single` is made once, when somebody first asks for it. */
val appModule = module {
    single<Logger> {
        val logcat = LogcatLogger(showsDebug = androidContext().isDebuggable)
        CrashReports.of(androidContext())?.loggerAbove(logcat) ?: logcat
    }
    single { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    single { openSettingsRepository(androidContext(), get()) }
    single { FirstLook(get(), get()) }
    single { openStorage(androidContext(), get()) }
    single { get<Storage>().tasks }
    single { get<Storage>().sync }
    single { get<Storage>().inbox }
    single { ExportSource(get(), get()) }
    single { Quests(get(), get(), get(), get()) }
    single { Supabase(questlineServer(androidContext().isPublished)) }
    single<SessionStore> {
        StoredSession(androidContext(), nameOfSession(androidContext().isPublished))
    }
    single { Account(get(), get()) }
    single { SyncEngine({ user -> SupabaseSyncClient(get(), get(), user) }, get(), get()) }
    single { Backup(get(), get(), get(), get(), get()) }
    single { Web() }
    single<ConnectionStore> { StoredConnections(androidContext()) }
    single {
        Connections(
            connectors = connectors(get()),
            store = get(),
            inbox = get(),
            quests = get(),
            scope = get(),
            logger = get(),
            time = TimeInSleep
        )
    }
    single { OwnChanges(get(), get(), get(), get(), get(), get()) }
    single<PhoneCalendar> { CalendarOnPhone(androidContext(), get()) }
    single { CalendarFeed(get(), get(), get()) }
    single { postHogClient(androidContext()) }
    single<Analytics> {
        if (androidContext().isPublished) PostHogAnalytics(get(), get()) else LogcatAnalytics()
    }
    single<StopSource> {
        val context = androidContext()
        if (context.isPublished) {
            PostHogStops(get(), context.versionCode(), get())
        } else {
            LocalStops()
        }
    }
    single { RemoteStops(get(), get(), TimeInSleep) }
    single {
        val context = androidContext()
        updatesOnAndroid(
            context = context,
            feed = ReleaseFeed(RELEASES),
            installed = context.versionCode(),
            logger = get(),
            answers = get(),
            isPanelInUse = PanelService::isInUse
        )
    }
    single { AnalyticsTracker(get(), get(), get()) }
    single { ScreenRecording(get(), get()) }
    single { PermissionAnswers(get(), get()) }
    single<PanelLinks> { LinksFromPanel(androidContext()) }
    single { PanelCareOnPhone(androidContext(), get(), get(), get()) } bind PanelCare::class
    single<NoticeCare> { NoticeCareOnPhone(androidContext(), get(), get()) }
    single<TitleWriter> { TitlesIfAllowed(TitlesOnPhone(get(), get()), get()) }
    single<NoticeLinks> { LinksToApp(androidContext()) }
    single<NoticeLogStore> { StoredNoticeLog(androidContext()) }
    single<AlarmClock> { SystemAlarm(androidContext()) }
    single<Notifier> { PhoneNotifier(androidContext(), get()) }
    single { NoticeReports(get(), get()) }
    single { AppOnScreen() } bind AppInFront::class
    single<DeviceClock> { ClockOnPhone(androidContext()) }
    single { PhoneOutlets(get(), get(), get(), get()) }
    single { NoticeEngine(get(), get(), get<CalendarFeed>().snapshots, get(), get(), get()) }
    single { MissedDays(get()) }
    single { aboutApp(androidContext()) }
    viewModel { TodayViewModel(get(), get<CalendarFeed>().snapshots, Surface.APP) }
    viewModel { UpcomingViewModel(get(), get<CalendarFeed>().snapshots) }
    viewModel { VaultViewModel(get()) }
    viewModel { (id: TaskId) -> DetailsViewModel(id, get()) }
    viewModel { LockInViewModel(get(), get<CalendarFeed>().snapshots) }
    viewModel { WrapUpViewModel(get()) }
    viewModel { CatchUpViewModel(get(), get(), get<AnalyticsTracker>()::catchUpShown) }
    viewModel { OpenRitual(get(), get()) }
    viewModel { PromptsViewModel(get(), get(), Surface.APP) }
    single { DeviceEraser(get<Connections>(), get()) }
    viewModel { AccountViewModel(get(), get(), get(), get(), get(), get()) }
    viewModel { ConnectionsViewModel(get()) }
    viewModel { InboxViewModel(get(), get(), get()) }
    viewModel {
        OnboardingViewModel(
            quests = get(),
            repository = get(),
            care = PhoneCare(get(), get()),
            saved = get(),
            onLeave = get<AnalyticsTracker>()::introStepLeft
        )
    }
    viewModel { SettingsViewModel(get(), get(), get(), get(), get()) }
}

private fun aboutApp(context: Context) = AboutApp(
    version = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty(),
    hasWallpaperColors = hasWallpaperColors,
    handleCanHide = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R,
    alarmsNeedPermission = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
    recordsScreens = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
)
