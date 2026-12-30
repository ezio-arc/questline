@file:OptIn(ExperimentalForeignApi::class)

package io.github.ezio4518.questline.mac

import io.github.ezio4518.questline.core.analytics.Analytics
import io.github.ezio4518.questline.core.analytics.AnalyticsTracker
import io.github.ezio4518.questline.core.analytics.PermissionAnswers
import io.github.ezio4518.questline.core.analytics.PostHogOverHttp
import io.github.ezio4518.questline.core.analytics.UsageNotesStore
import io.github.ezio4518.questline.core.analytics.UsageSender
import io.github.ezio4518.questline.core.connect.ConnectionStore
import io.github.ezio4518.questline.core.connect.Web
import io.github.ezio4518.questline.core.connect.connectors
import io.github.ezio4518.questline.core.data.Backup
import io.github.ezio4518.questline.core.data.CalendarFeed
import io.github.ezio4518.questline.core.data.Connections
import io.github.ezio4518.questline.core.data.DeviceEraser
import io.github.ezio4518.questline.core.data.LoginItem
import io.github.ezio4518.questline.core.data.NoticeCare
import io.github.ezio4518.questline.core.data.OwnChanges
import io.github.ezio4518.questline.core.data.PhoneCalendar
import io.github.ezio4518.questline.core.data.Quests
import io.github.ezio4518.questline.core.data.RemoteStops
import io.github.ezio4518.questline.core.data.StopSource
import io.github.ezio4518.questline.core.data.Storage
import io.github.ezio4518.questline.core.data.Surface
import io.github.ezio4518.questline.core.data.openSettingsRepository
import io.github.ezio4518.questline.core.data.openStorage
import io.github.ezio4518.questline.core.logging.Logger
import io.github.ezio4518.questline.core.model.IntroStep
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
import io.github.ezio4518.questline.feature.details.DetailsViewModel
import io.github.ezio4518.questline.feature.inbox.InboxViewModel
import io.github.ezio4518.questline.feature.onboarding.OnboardingViewModel
import io.github.ezio4518.questline.feature.onboarding.PhoneCare
import io.github.ezio4518.questline.feature.rituals.CatchUpViewModel
import io.github.ezio4518.questline.feature.rituals.LockInViewModel
import io.github.ezio4518.questline.feature.rituals.MissedDays
import io.github.ezio4518.questline.feature.rituals.OpenRitual
import io.github.ezio4518.questline.feature.rituals.WrapUpViewModel
import io.github.ezio4518.questline.feature.settings.AboutApp
import io.github.ezio4518.questline.feature.settings.AccountViewModel
import io.github.ezio4518.questline.feature.settings.ConnectionsViewModel
import io.github.ezio4518.questline.feature.settings.ExportSource
import io.github.ezio4518.questline.feature.settings.SettingsGroup
import io.github.ezio4518.questline.feature.settings.SettingsViewModel
import io.github.ezio4518.questline.feature.today.TodayViewModel
import io.github.ezio4518.questline.feature.upcoming.UpcomingViewModel
import io.github.ezio4518.questline.feature.vault.VaultViewModel
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.bind
import org.koin.dsl.module
import platform.EventKit.EKEventStore
import platform.Foundation.NSBundle
import platform.Foundation.NSProcessInfo
import platform.UserNotifications.UNUserNotificationCenter

/** Who gets what. Each `single` is made once, when somebody first asks for it. */
internal val macModule = module {
    single<Logger> { LoggerOnMac() }
    single { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    single { openSettingsRepository(get()) }
    single { openStorage(get()) }
    single { get<Storage>().tasks }
    single { get<Storage>().sync }
    single { get<Storage>().inbox }
    single { ExportSource(get(), get()) }
    single { Quests(get(), get(), get(), get()) }
    single { Supabase(questlineServer(isPublished)) }
    single<SessionStore> { SessionInKeychain(get(), nameOfSession(isPublished)) }
    single { Account(get(), get()) }
    single { SyncEngine({ user -> SupabaseSyncClient(get(), get(), user) }, get(), get()) }
    single { UsageSender(version, build, "macOS", systemVersion()) }
    single<UsageNotesStore> { UsageNotesOnMac() }
    single { PostHogOverHttp(get(), get(), get(), get()) }
    single<Analytics> { if (hasReleaseSignature()) get<PostHogOverHttp>() else ConsoleAnalytics }
    single<StopSource> { if (hasReleaseSignature()) get<PostHogOverHttp>() else NoStops }
    single { RemoteStops(get(), get()) }
    single { AnalyticsTracker(get(), get(), get()) }
    single { PermissionAnswers(get(), get()) }
    single { Backup(get(), get(), get(), get(), get()) }
    single { Web() }
    single<ConnectionStore> { ConnectionsInKeychain(get()) }
    single {
        Connections(
            connectors(get()),
            get(),
            get(),
            get(),
            get(),
            get()
        )
    }
    single { OwnChanges(get(), get(), get(), get(), get(), get()) }
    single { SyncOnMac(get(), get(), get(), get()) }
    single { DayOnMac(get(), sync = get<Backup>()::syncBeforeTheDay) }
    single { EKEventStore() }
    single<PhoneCalendar> { CalendarOnMac(get()) }
    single { CalendarFeed(get(), get(), get()) }
    single { CalendarAccessOnMac(get(), get(), get(), get(), get()) }
    single { UNUserNotificationCenter.currentNotificationCenter() }
    single<NoticeCare> { NoticeCareOnMac(get(), get()) }
    single<NoticeLogStore> { NoticeLogOnMac() }
    single<AlarmClock> { AlarmOnMac(get()) { get<NoticesOnMac>().look() } }
    single {
        NotifierOnMac(get(), get()) { get<NoticeCare>().health.value.isAllowed }
    } bind Notifier::class
    single { NoticeReports(get(), get()) }
    single { WindowInFront() } bind AppInFront::class
    single<DeviceClock> { ClockOnMac() }
    single { PhoneOutlets(get(), get(), get(), get()) }
    single { NoticeEngine(get(), get(), get<CalendarFeed>().snapshots, get(), get(), get()) }
    single { NoticesOnMac(get(), get(), get(), get(), get()) }
    single<LoginItem> { LoginItemOnMac(get()) }
    single<TitleWriter> { TitlesOnMac(get()) }
    single { MissedDays(get()) }
    single { Displays() }
    viewModel { TodayViewModel(get(), get<CalendarFeed>().snapshots, Surface.APP) }
    viewModel { UpcomingViewModel(get(), get<CalendarFeed>().snapshots) }
    viewModel { VaultViewModel(get()) }
    viewModel { (id: TaskId) -> DetailsViewModel(id, get()) }
    viewModel { LockInViewModel(get(), get<CalendarFeed>().snapshots) }
    viewModel { WrapUpViewModel(get()) }
    viewModel { CatchUpViewModel(get(), get(), get<AnalyticsTracker>()::catchUpShown) }
    viewModel { OpenRitual(get(), get()) }
    single { DeviceEraser(get<Connections>(), get()) }
    viewModel { AccountViewModel(get(), get(), get(), get(), get(), get()) }
    viewModel { ConnectionsViewModel(get()) }
    viewModel { InboxViewModel(get(), get(), get()) }
    viewModel {
        OnboardingViewModel(
            quests = get(),
            repository = get(),
            care = PhoneCare(NoEdgePanel, get()),
            saved = get(),
            onLeave = get<AnalyticsTracker>()::introStepLeft,
            pages = IntroStep.ON_MAC,
            hasNotch = get<Displays>().hasNotch
        )
    }
    viewModel {
        SettingsViewModel(
            repository = get(),
            panelCare = NoEdgePanel,
            noticeCare = get(),
            calendar = get(),
            about = aboutApp(),
            loginItem = get(),
            hasNotch = get<Displays>().hasNotch
        )
    }
}

private fun aboutApp() = AboutApp(
    version = version,
    hasWallpaperColors = false,
    handleCanHide = false,
    alarmsNeedPermission = false,
    recordsScreens = false,
    groups = SettingsGroup.entries.toSet() - SettingsGroup.EDGE_PANEL
)

private val version: String get() = info("CFBundleShortVersionString").orEmpty()

private val build: Int get() = info("CFBundleVersion")?.toIntOrNull() ?: 0

/** A build without a release number has the 1, see the build file of this module. */
private val isPublished: Boolean get() = build > 1

private fun info(key: String) = NSBundle.mainBundle.objectForInfoDictionaryKey(key) as? String

/** Such as `26.3.0`. */
private fun systemVersion(): String = NSProcessInfo.processInfo.operatingSystemVersion.useContents {
    "$majorVersion.$minorVersion.$patchVersion"
}
