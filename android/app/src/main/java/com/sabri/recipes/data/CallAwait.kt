package com.sabri.recipes.data

import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Response
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Runs the call and hands the response to [block] on OkHttp's thread. Cancelling the coroutine
 * cancels the call, which also stops a body that's still being sent or read. The response is always
 * closed, so [block] has to read everything that's needed.
 */
internal suspend fun <T> Call.await(block: (Response) -> T): T = suspendCancellableCoroutine { cont ->
    cont.invokeOnCancellation { cancel() }
    enqueue(object : Callback {
        override fun onFailure(call: Call, e: IOException) = cont.resumeWithException(e)
        override fun onResponse(call: Call, response: Response) {
            val result = runCatching { response.use(block) }
            result.fold({ cont.resume(it) }, { cont.resumeWithException(it) })
        }
    })
}
