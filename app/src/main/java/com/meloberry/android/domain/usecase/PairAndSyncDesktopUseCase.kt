package com.meloberry.android.domain.usecase

import com.meloberry.android.domain.model.PairedDesktop
import com.meloberry.android.domain.model.PairingQrData
import com.meloberry.android.domain.model.SyncOutcome
import com.meloberry.android.domain.repository.LanSyncRepository
import javax.inject.Inject

data class PairAndSyncResult(
    val pairedDesktop: PairedDesktop,
    val syncOutcome: SyncOutcome
)

class PairAndSyncDesktopUseCase @Inject constructor(
    private val lanSyncRepository: LanSyncRepository
) {
    suspend operator fun invoke(
        qrData: PairingQrData,
        deviceName: String? = null
    ): Result<PairAndSyncResult> {
        val pairResult = lanSyncRepository.pairWithDesktop(qrData, deviceName)
        return pairResult.map { desktop ->
            val outcome = lanSyncRepository.syncNow()
            PairAndSyncResult(pairedDesktop = desktop, syncOutcome = outcome)
        }
    }
}
