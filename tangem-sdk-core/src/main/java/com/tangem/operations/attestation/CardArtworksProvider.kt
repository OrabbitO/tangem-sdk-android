package com.tangem.operations.attestation

import com.tangem.Log
import com.tangem.common.CompletionResult
import com.tangem.common.card.EllipticCurve
import com.tangem.common.card.FirmwareVersion
import com.tangem.common.core.TangemSdkError
import com.tangem.common.extensions.hexToBytes
import com.tangem.common.extensions.toHexString
import com.tangem.common.services.ArtworksStorage
import com.tangem.crypto.CryptoUtils
import com.tangem.operations.attestation.api.TangemApiResult
import com.tangem.operations.attestation.api.TangemApiService
import com.tangem.operations.attestation.api.models.CardArtworks
import com.tangem.operations.attestation.verification.ManufacturerPublicKey
import com.tangem.operations.attestation.verification.ManufacturerPublicKeyProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class CardArtworksProvider(
    private val tangemApiService: TangemApiService,
    artworksDirectory: File,
) {

    private val store = ArtworksStorage(artworksDirectory)

    suspend fun getArtwork(
        cardId: String,
        manufacturerName: String,
        firmwareVersion: FirmwareVersion,
        cardPublicKey: ByteArray,
        size: ArtworkSize,
    ): CompletionResult<ByteArray> = withContext(Dispatchers.IO) {
        store.get(cardId, cardPublicKey, size)?.let {
            CompletionResult.Success(it)
        } ?: when (val result = tangemApiService.getCardArtworks(cardId, cardPublicKey.toHexString())) {
            TangemApiResult.NotFound -> {
                CompletionResult.Failure(
                    TangemSdkError.NetworkError(customMessage = "Empty response: artworks not found"),
                )
            }
            is TangemApiResult.Failure -> {
                CompletionResult.Failure(
                    TangemSdkError.NetworkError(customMessage = "Empty response: ${result.cause.message}"),
                )
            }
            is TangemApiResult.Success -> {
                val manufacturerPublicKey = ManufacturerPublicKeyProvider(firmwareVersion, manufacturerName).get()
                    ?: return@withContext CompletionResult.Failure(TangemSdkError.VerificationFailed())
                verifyArtwork(cardId, manufacturerPublicKey, cardPublicKey, size, result.data)
            }
        }
    }

    @Suppress("LongParameterList")
    private suspend fun verifyArtwork(
        cardId: String,
        manufacturerPublicKey: ManufacturerPublicKey,
        cardPublicKey: ByteArray,
        size: ArtworkSize,
        response: CardArtworks,
    ): CompletionResult<ByteArray> = withContext(Dispatchers.IO) {
        if (response.imageLargeSignature.isEmpty() || response.imageLargeUrl.isEmpty()) {
            return@withContext CompletionResult.Failure(TangemSdkError.VerificationFailed())
        }

        val hasSmallImage = !response.imageSmallUrl.isNullOrEmpty() && !response.imageSmallSignature.isNullOrEmpty()

        val largeImage = getVerifiedImage(
            url = response.imageLargeUrl,
            signature = response.imageLargeSignature,
            size = ArtworkSize.LARGE,
            manufacturerPublicKey = manufacturerPublicKey,
        )
        if (largeImage is CompletionResult.Failure) {
            return@withContext CompletionResult.Failure(TangemSdkError.VerificationFailed())
        }
        val smallImage = if (hasSmallImage) {
            getVerifiedImage(
                url = requireNotNull(response.imageSmallUrl),
                signature = requireNotNull(response.imageSmallSignature),
                size = ArtworkSize.SMALL,
                manufacturerPublicKey = manufacturerPublicKey,
            )
        } else {
            null
        }
        storeImages(largeImage, smallImage, cardId, cardPublicKey)

        when (size) {
            ArtworkSize.LARGE -> largeImage
            ArtworkSize.SMALL -> if (smallImage != null && smallImage is CompletionResult.Success) {
                smallImage
            } else {
                Log.error { "CardArtworksProvider: No small image" }
                largeImage
            }
        }
    }

    private suspend fun getVerifiedImage(
        url: String,
        manufacturerPublicKey: ManufacturerPublicKey,
        signature: String,
        size: ArtworkSize,
    ): CompletionResult<ByteArray> = withContext(Dispatchers.IO) {
        when (val imageResult = downloadImage(url)) {
            is CompletionResult.Failure -> imageResult
            is CompletionResult.Success -> {
                val artworkId = getArtworkIdFromUrl(url)
                val prefix = "artwork|${size.name.lowercase()}|$artworkId|".encodeToByteArray()
                val message = prefix + imageResult.data

                val isValid = CryptoUtils.verify(
                    publicKey = manufacturerPublicKey.value.hexToBytes(),
                    message = message,
                    signature = signature.hexToBytes(),
                    curve = EllipticCurve.Secp256k1,
                )

                if (isValid) {
                    CompletionResult.Success(imageResult.data)
                } else {
                    CompletionResult.Failure(TangemSdkError.VerificationFailed())
                }
            }
        }
    }

    private fun getArtworkIdFromUrl(url: String): String {
        return url.substringAfterLast('/').substringBeforeLast('.')
    }

    private suspend fun downloadImage(url: String): CompletionResult<ByteArray> {
        return when (val result = tangemApiService.downloadArtwork(url)) {
            is TangemApiResult.Success -> CompletionResult.Success(result.data)
            TangemApiResult.NotFound -> CompletionResult.Failure(TangemSdkError.NetworkError("Artwork image not found"))
            is TangemApiResult.Failure -> CompletionResult.Failure(TangemSdkError.ExceptionError(result.cause))
        }
    }

    private fun storeImages(
        largeImage: CompletionResult<ByteArray>,
        smallImage: CompletionResult<ByteArray>?,
        cardId: String,
        cardPublicKey: ByteArray,
    ) {
        if (smallImage != null && smallImage is CompletionResult.Success) {
            store.store(cardId, cardPublicKey, ArtworkSize.SMALL, smallImage.data)
        } else if (largeImage is CompletionResult.Success) {
            store.store(cardId, cardPublicKey, ArtworkSize.SMALL, largeImage.data)
        }
        if (largeImage is CompletionResult.Success) {
            store.store(cardId, cardPublicKey, ArtworkSize.LARGE, largeImage.data)
        }
    }

    private companion object {

        const val VERIFY = "https://verify.tangem.com/"

        fun getUrlForArtwork(cardId: String, cardPublicKey: String, artworkId: String): String {
            return VERIFY + "card/artwork" + "?artworkId=$artworkId&CID=$cardId&publicKey=$cardPublicKey"
        }
    }
}