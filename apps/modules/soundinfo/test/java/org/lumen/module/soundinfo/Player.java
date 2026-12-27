// SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
package org.lumen.module.soundinfo;

import java.util.Locale;
import java.util.Map;

import com.google.gson.Gson;
import org.lumen.modules.testkit.ModuleFiles;

/** Kodi as the module hears it: its answers in the form of its remote control. And the English texts of the module. */
final class Player implements Kodi.Wire {
    private static final Map<String, String> ENGLISH = ModuleFiles.strings("res/values/strings.xml");
    static final SoundCard.Texts TEXTS = (name, args) -> String.format(Locale.ROOT, ENGLISH.get(name), args);

    boolean answers = true, plays = true;
    String file = "/storage/emulated/0/Movies/film.mkv";
    double seconds = 1.5;

    @Override public String call(String request) {
        if (!answers) return null;
        String method = Kodi.str(Kodi.at(Kodi.parse(request), "method"));
        return "{\"id\":" + KodiSocket.idOf(request) + ",\"jsonrpc\":\"2.0\",\"result\":" + switch (method) {
            case "Player.GetActivePlayers" -> plays ? "[{\"playerid\":1,\"playertype\":\"internal\",\"type\":\"video\"}]" : "[]";
            case "Player.GetItem" -> "{\"item\":{\"file\":" + new Gson().toJson(file) + ",\"label\":\"film\",\"type\":\"movie\"}}";
            default -> "{\"currentaudiostream\":{\"bitrate\":0,\"channels\":8,\"codec\":\"truehd\",\"index\":1,\"language\":\"eng\",\"name\":\"TrueHD 7.1\"},\"speed\":1,"
                    + "\"time\":{\"hours\":0,\"milliseconds\":" + Math.round(seconds % 1 * 1000) + ",\"minutes\":0,\"seconds\":" + (int) seconds + "}}";
        } + "}";
    }
}
