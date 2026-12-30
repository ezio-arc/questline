package io.github.ezio4518.questline

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import io.github.ezio4518.questline.core.connect.Connector
import io.github.ezio4518.questline.core.data.Surface
import io.github.ezio4518.questline.core.model.TaskId
import io.github.ezio4518.questline.core.sync.Backend
import io.github.ezio4518.questline.feature.onboarding.PhoneCare
import io.github.ezio4518.questline.update.ReleaseFeed
import kotlinx.coroutines.flow.Flow
import org.junit.Test
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.test.verify.verify

class AppModuleTest {
    private val fromAndroid = listOf(Context::class, SavedStateHandle::class)

    private val givenByHand = listOf(
        Backend::class,
        Connector::class,
        ReleaseFeed::class,
        PhoneCare::class,
        TaskId::class,
        Surface::class,
        Flow::class,
        Boolean::class,
        Function0::class,
        Function1::class,
        Function2::class,
        Function3::class
    )

    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun everythingThatIsAskedForIsThere() {
        appModule.verify(extraTypes = fromAndroid + givenByHand)
    }
}
