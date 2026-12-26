package de.mm20.launcher2.schoolbrief

import de.mm20.launcher2.schoolbrief.live.LiveBriefRepository
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val schoolBriefModule = module {
    single<BriefRepository> { LiveBriefRepository(androidContext()) }
    single<AbiRepository> { de.mm20.launcher2.schoolbrief.live.LiveAbiRepository(androidContext()) }
    single<SchoolChat> { GeminiSchoolChat(androidContext(), get()) }
}
