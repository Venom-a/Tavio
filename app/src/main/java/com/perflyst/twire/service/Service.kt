package com.perflyst.twire.service

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.util.DisplayMetrics
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import androidx.annotation.AttrRes
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.google.common.cache.CacheBuilder
import com.google.common.cache.CacheLoader
import com.google.common.cache.LoadingCache
import com.perflyst.twire.R
import com.perflyst.twire.TwireApplication
import com.perflyst.twire.activities.main.MyChannelsFragment
import com.perflyst.twire.activities.main.MyStreamsFragment
import com.perflyst.twire.activities.main.TopGamesFragment
import com.perflyst.twire.activities.main.TopStreamsFragment
import com.perflyst.twire.misc.SecretKeys
import com.perflyst.twire.model.ChannelInfo
import com.perflyst.twire.model.UserInfo
import com.perflyst.twire.service.Settings.startPage
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import timber.log.Timber
import java.io.IOException
import java.net.MalformedURLException
import java.net.URL
import java.util.Optional
import java.util.Random
import java.util.TreeMap
import java.util.concurrent.TimeUnit

/**
 * Created by Sebastian Rask on 12-02-2015.
 * Class made purely for adding utility methods for other classes
 */
// TODO: Split this service out to multiple more cohesive service classes
object Service {
    val client: OkHttpClient = OkHttpClient.Builder()
        .readTimeout(5, TimeUnit.SECONDS)
        .connectTimeout(3, TimeUnit.SECONDS)
        .build()

    val errorEmote: String
        get() {
            val emotes = arrayOf(
                "('.')",
                "('x')",
                "(>_<)",
                "(>.<)",
                "(;-;)",
                "\\(o_o)/",
                "(O_o)",
                "(o_0)",
                "(≥o≤)",
                "(≥o≤)",
                "(·.·)",
                "(·_·)"
            )
            val rnd = Random()
            return emotes[rnd.nextInt(emotes.size - 1)]
        }

    /**
     * Returns an intent with the right destination activity.
     *
     * @param context The context from which the method is called
     * @return The intent
     */
    fun getStartPageClass(context: Context): Class<out Fragment> {
        val title = startPage

        var activityClass: Class<out Fragment> = MyStreamsFragment::class.java
        when (title) {
            context.getString(R.string.navigation_drawer_follows_title) -> {
                activityClass = MyChannelsFragment::class.java
            }

            context.getString(R.string.navigation_drawer_top_streams_title) -> {
                activityClass = TopStreamsFragment::class.java
            }

            context.getString(R.string.navigation_drawer_top_games_title) -> {
                activityClass = TopGamesFragment::class.java
            }
        }

        return activityClass
    }

    /**
     * Finds and returns an attribute color. If it was not found the method returns the default color
     */
    @JvmStatic
    fun getColorAttribute(
        @AttrRes attribute: Int,
        @ColorRes defaultColor: Int,
        context: Context
    ): Int {
        val a = TypedValue()
        context.theme.resolveAttribute(attribute, a, true)
        return if (a.type >= TypedValue.TYPE_FIRST_COLOR_INT && a.type <= TypedValue.TYPE_LAST_COLOR_INT) {
            a.data
        } else {
            ContextCompat.getColor(context, defaultColor)
        }
    }

    /**
     * Gets the accent color from the current theme
     */
    fun getAccentColor(mContext: Context): Int {
        val typedValue = TypedValue()

        val a = mContext.obtainStyledAttributes(
            typedValue.data,
            intArrayOf(androidx.appcompat.R.attr.colorAccent)
        )
        val color = a.getColor(0, 0)

        a.recycle()

        return color
    }

    fun startNotifications(context: Context?) {
    }

    /**
     * Does the opposite of the View.bringToFront() method
     *
     * @param v the view you want to send to the back
     */
    fun bringToBack(v: View) {
        val parent = v.parent as ViewGroup?
        if (null != parent) {
            parent.removeView(v)
            parent.addView(v, 0)
        }
    }

    /**
     * Returns the height of the device screen
     */
    fun getScreenHeight(context: Context): Int {
        val wm = ContextCompat.getSystemService(context, WindowManager::class.java)
        val displayMetrics = DisplayMetrics()
        wm?.defaultDisplay?.getMetrics(displayMetrics)
        return displayMetrics.heightPixels
    }

    fun urlToJSONString(urlToRead: String): String {
        // Alright, so sometimes Twitch decides that our client ID should be blocked. Currently only happens for the hidden /api endpoints.
        // IF we are being blocked, then retry the request with Twitch web ClientID. They are typically not blocking this.
        var result = urlToJSONString(
            urlToRead,
            true
        ) // "{\"error\":\"Gone\",\"status\":410,\"message\":\"this API has been removed.\"}";
        var retryWithWebClientId = false
        if (result == null || result.isEmpty()) {
            retryWithWebClientId = true
        } else {
            try {
                val resultJson = JSONObject(result)
                val status = resultJson.getInt("status")
                val error = resultJson.getString("error")
                retryWithWebClientId = status == 410 || error == "Gone"
            } catch (_: Exception) {
            }
        }

        if (retryWithWebClientId) {
            result = urlToJSONString(urlToRead, false)
        }

        return result ?: ""
    }

    fun urlToJSONString(urlToRead: String, useOurClientId: Boolean): String? {
        val clientId: String = if (useOurClientId) {
            SecretKeys.APPLICATION_CLIENT_ID
        } else {
            SecretKeys.TWITCH_WEB_CLIENT_ID
        }

        val request = Request.Builder()
            .url(urlToRead)
            .header("Client-ID", clientId)
            .header("Accept", "application/vnd.twitchtv.v5+json")
            .build()

        return urlToJSONString(request)
    }

    fun graphQL(
        operation: String,
        hash: String,
        variables: MutableMap<String, Any?>
    ): JSONObject? {
        val query =
            "[{\"operationName\":\"$operation\",\"variables\":${JSONObject(variables)},\"extensions\":{\"persistedQuery\":{\"version\":1,\"sha256Hash\":\"$hash\"}}}]"

        return sendGraphQL(query)
    }

    /**
     * Runs a written out query, for data that none of Twitch's stored operations return
     */
    fun graphQL(query: String, variables: Map<String, Any?> = emptyMap()): JSONObject? {
        val operation = JSONObject()
            .put("query", query)
            .put("variables", JSONObject(variables))

        return sendGraphQL(JSONArray().put(operation).toString())
    }

    private fun sendGraphQL(body: String): JSONObject? {
        val request = Request.Builder()
            .url("https://gql.twitch.tv/gql")
            .header("Client-ID", SecretKeys.TWITCH_GRAPHQL_ID)
            .post(body.toRequestBody("application/json".toMediaType()))
            .build()

        val result = urlToJSONString(request) ?: return null

        try {
            val array = JSONArray(result)
            return array.getJSONObject(0).getJSONObject("data")
        } catch (e: JSONException) {
            Timber.e(e)
            return null
        }
    }

    fun urlToJSONString(request: Request): String? {
        val response = makeRequest(request) ?: return null

        val result = response.body

        if (result == null || result.isEmpty() || result[0] != '{' && result[0] != '[') {
            Timber.tag("URL TO JSON STRING").v("%s did not successfully get read", request.url)
            Timber.tag("URL TO JSON STRING").v("Result of reading - %s", result)
        }

        return result
    }

    fun makeRequest(request: Request): SimpleResponse? {
        val response: Response?
        try {
            response = client.newCall(request).execute()
            return SimpleResponse(response)
        } catch (_: IOException) {
            return null
        }
    }

    fun getStreamerInfoFromUserId(streamerId: String): ChannelInfo? {
        val users = try {
            TwireApplication.helix.getUsers(null, listOf(streamerId), null).execute().users
        } catch (e: Exception) {
            // No connection or an expired login shouldn't take the whole app down
            Timber.e(e, "Failed to fetch the streamer's info")
            return null
        }
        if (users.isEmpty()) return null

        return ChannelInfo(users[0]!!)
    }

    /**
     * Connects to the database containing data of user follows. Loops through every record of in the database and creates a StreamerInfo object for these
     */
    fun getStreamerInfoFromDB(context: Context?): MutableMap<String, ChannelInfo> {
        val subscriptions: MutableMap<String, ChannelInfo> = TreeMap<String, ChannelInfo>()
        val mDbHelper = SubscriptionsDbHelper(context)
        val DISTINCT = true
        val allColumns = arrayOf<String?>(
            SubscriptionsDbHelper.COLUMN_ID,
            SubscriptionsDbHelper.COLUMN_STREAMER_NAME,
            SubscriptionsDbHelper.COLUMN_DISPLAY_NAME,
            SubscriptionsDbHelper.COLUMN_DESCRIPTION,
            SubscriptionsDbHelper.COLUMN_FOLLOWERS,
            SubscriptionsDbHelper.COLUMN_UNIQUE_VIEWS,
            SubscriptionsDbHelper.COLUMN_LOGO_URL,
            SubscriptionsDbHelper.COLUMN_VIDEO_BANNER_URL,
            SubscriptionsDbHelper.COLUMN_PROFILE_BANNER_URL,
            SubscriptionsDbHelper.COLUMN_NOTIFY_WHEN_LIVE
        )

        // Get the data repository in read mode
        val db = mDbHelper.readableDatabase

        val cursor = db.query(
            DISTINCT,
            SubscriptionsDbHelper.TABLE_NAME,
            allColumns,
            null, null, null, null, null, null
        )

        if (cursor.moveToFirst()) {
            while (!cursor.isAfterLast) {
                val streamerId = cursor.getString(0)
                val streamerName = cursor.getString(1)
                val displayName = cursor.getString(2)
                val streamDescription = cursor.getString(3)
                val followers = cursor.getInt(4)
                var logo: URL? = null
                var videoBanner: URL? = null
                var profileBanner: URL? = null
                val notifyWhenLive = cursor.getInt(9) == 1

                // Make sure the streamer has uploaded pictures
                try {
                    if (!cursor.isNull(6)) logo = URL(cursor.getString(6))

                    if (!cursor.isNull(7)) videoBanner = URL(cursor.getString(7))

                    if (!cursor.isNull(8)) profileBanner = URL(cursor.getString(8))
                } catch (e: MalformedURLException) {
                    Timber.e(e)
                }

                // Create new StreamerInfo object from data fetched from database
                val mChannelInfo = ChannelInfo(
                    UserInfo(streamerId, streamerName, displayName),
                    streamDescription, followers, logo, videoBanner, profileBanner
                )
                mChannelInfo.isNotifyWhenLive = notifyWhenLive
                subscriptions[mChannelInfo.displayName] = mChannelInfo

                // Move to the next record in the database
                cursor.moveToNext()
            }
        }

        cursor.close()
        db.close()

        return subscriptions
    }

    /**
     * Determines whether or not a followed channel came from the user's Twitch account.
     * This is done by looking in the SQLite database
     */
    fun isUserTwitch(streamerId: String?, context: Context?): Boolean {
        val mDbHelper = SubscriptionsDbHelper(context)
        val db = mDbHelper.readableDatabase
        val query =
            "SELECT * FROM ${SubscriptionsDbHelper.TABLE_NAME} WHERE ${SubscriptionsDbHelper.COLUMN_ID}='$streamerId';"
        var result = false
        val cursor = db.rawQuery(query, null)
        val columnIndex =
            cursor.getColumnIndex(SubscriptionsDbHelper.COLUMN_IS_TWITCH_FOLLOW)
        if (cursor.moveToFirst()) {
            result = cursor.getInt(columnIndex) > 0
        }
        cursor.close()
        db.close()
        return result
    }

    fun updateStreamerInfoDbWithValues(values: ContentValues?, context: Context?, id: String?) {
        updateStreamerInfoDbWithValues(
            values,
            context,
            "${SubscriptionsDbHelper.COLUMN_ID}=?",
            arrayOf(id)
        )
    }

    private fun updateStreamerInfoDbWithValues(
        values: ContentValues?,
        context: Context?,
        whereClause: String?,
        whereArgs: Array<String?>?
    ) {
        val helper = SubscriptionsDbHelper(context)

        try {
            val db = helper.writableDatabase

            if (isDbSafe(db)) {
                db.update(
                    SubscriptionsDbHelper.TABLE_NAME,
                    values,
                    whereClause,
                    whereArgs
                )
            }

            db.close()
        } catch (e: Exception) {
            Timber.e(e)
        }
    }

    private fun isDbSafe(db: SQLiteDatabase): Boolean {
        return db.isOpen && !db.isReadOnly && !db.isDbLockedByCurrentThread()
    }

    fun clearStreamerInfoDb(context: Context?) {
        Timber.i("CLEARING STREAMERINFO DATABASE")
        TempStorage.loadedStreamers.clear()
        val helper = SubscriptionsDbHelper(context)
        helper.onUpgrade(
            helper.writableDatabase,
            SubscriptionsDbHelper.DATABASE_VERSION,
            SubscriptionsDbHelper.DATABASE_VERSION + 1
        )
    }

    fun dpToPixels(context: Context, dp: Float): Int {
        val scale = context.resources.displayMetrics.density
        return (dp * scale + 0.5f).toInt()
    }

    var gameNameCache: LoadingCache<String, Optional<String>> = CacheBuilder.newBuilder()
        .maximumSize(100)
        .build(object : CacheLoader<String, Optional<String>>() {
            override fun load(gameId: String): Optional<String> {
                val games = TwireApplication.helix.getGames(null, listOf(gameId), null, null)
                    .execute()
                    .games
                return if (games.isEmpty()) Optional.empty() else Optional.of(games[0].name)
            }
        })

    class SimpleResponse(response: Response) {
        var code: Int
        var body: String? = null
        var response: Response?

        init {
            checkNotNull(response.body)

            code = response.code
            this.response = response

            try {
                body = response.body!!.string()
            } catch (_: IOException) {
            }
        }
    }
}
