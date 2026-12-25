#!/bin/sh
# SPDX-License-Identifier: LicenseRef-PolyForm-Noncommercial-1.0.0
# Auto colour space, mutation check: every rule of the module (the label table, the Dolby Vision exception, the timing,
# one write per event, ownership and the per-slot memory, the per-input choices, the scope) and of Core's colorspace
# capability is broken one at a time in a scratch tree; test/run.sh must go red for each (killed). A mutant whose text is
# gone counts as BROKEN.
#   sh apps/modules/auto-colorspace/test/mutate.sh            (MUT_ONLY=<regex>: only the mutants whose name matches)
set -u
HERE=$(cd "$(dirname "$0")/.." && pwd)
G=$(cd "$HERE/../../.." && pwd)
JAVA_HOME=${JAVA_HOME:-$(/usr/libexec/java_home -v 21 2>/dev/null || /usr/libexec/java_home -v 17)}
export JAVA_HOME
W=$(mktemp -d "${TMPDIR:-/tmp}/autocs_mut.XXXXXX") || exit 2
: "${W:?}"
trap 'rm -rf "$W"' EXIT
KILLED=0
SURVIVED=0
copy() {
  rm -rf "$W/g"
  mkdir -p "$W/g/apps/modules" "$W/g/apps/core/lumen-core" "$W/g/apps/core/lumen-module-api" \
    "$W/g/apps/core/lumen-netapi/src/org/lumen/netapi"
  cp -R "$HERE" "$W/g/apps/modules/auto-colorspace"
  cp -R "$G/apps/core/lumen-core/src" "$W/g/apps/core/lumen-core/src"
  cp -R "$G/apps/core/lumen-module-api/src" "$W/g/apps/core/lumen-module-api/src"
  cp "$G/apps/core/lumen-netapi/src/org/lumen/netapi/Projector.java" "$W/g/apps/core/lumen-netapi/src/org/lumen/netapi/"
}
mut() {
  if [ -n "${MUT_ONLY:-}" ] && ! printf '%s\n' "$1" | grep -Eq "$MUT_ONLY"; then return; fi
  copy
  python3 - "$W/g/$2" "$3" "$4" <<'PY' || { echo "BROKEN mutant $1 (text not found)"; SURVIVED=$((SURVIVED + 1)); return; }
import sys
p, old, new = sys.argv[1:4]
s = open(p, encoding="utf-8").read()
if s.count(old) != 1:
    sys.exit(1)
open(p, "w", encoding="utf-8").write(s.replace(old, new, 1))
PY
  if sh "$W/g/apps/modules/auto-colorspace/test/run.sh" > "$W/log" 2>&1; then
    echo "SURVIVED $1"; SURVIVED=$((SURVIVED + 1))
  else
    echo "killed   $1   $(grep -m1 '^FAIL' "$W/log" | cut -c1-110)"; KILLED=$((KILLED + 1))
  fi
}
copy
if sh "$W/g/apps/modules/auto-colorspace/test/run.sh" > "$W/log" 2>&1; then echo "ok       unmutated"; else echo "FAIL unmutated"; tail -5 "$W/log"; exit 1; fi
A=apps/modules/auto-colorspace/src/org/lumen/module/autocolorspace/AutoColorSpace.java
D=apps/modules/auto-colorspace/src/org/lumen/module/autocolorspace/Driver.java
M=apps/modules/auto-colorspace/src/org/lumen/module/autocolorspace/Memory.java
K=apps/core/lumen-core/src/org/lumen/core/ColorSpaceCap.java
# the label table
mut dv_exception_dropped "$A" "case LABEL_BT709: want = hdr == HDR_DOLBY_VISION ? BT2020 : BT709; break;" "case LABEL_BT709: want = BT709; break;"
mut dv_exception_for_all_hdr "$A" "case LABEL_BT709: want = hdr == HDR_DOLBY_VISION ? BT2020 : BT709; break;" "case LABEL_BT709: want = hdr != HDR_SDR ? BT2020 : BT709; break;"
mut no_label_hdr_is_709 "$A" "case LABEL_NONE: want = hdr != HDR_SDR ? BT2020 : BT709; break;" "case LABEL_NONE: want = BT709; break;"
mut no_label_sdr_is_2020 "$A" "case LABEL_NONE: want = hdr != HDR_SDR ? BT2020 : BT709; break;" "case LABEL_NONE: want = BT2020; break;"
mut p3_label_guessed_2020 "$A" "case LABEL_P3: want = P3; break;" "case LABEL_P3: want = BT2020; break;"
mut label_2020_hdr_forced "$A" "case LABEL_BT2020: want = BT2020; break;" "case LABEL_BT2020: want = hdr == HDR_SDR ? BT2020 : BT709; break;"
mut other_code_taken "$A" "default: return null;" "default: want = NATIVE; break;"
mut hdr_unread_decides "$A" "if (hdr < 0) return null;" ""
mut option_missing_ignored "$A" "return options.contains(want) ? want : null;" "return want;"
# when
mut hdr_event_no_check "$A" "        immediate = true;" "        immediate = false;"
mut first_check_early "$A" "{5_000L, 10_000L, 20_000L}" "{500L, 10_000L, 20_000L}"
mut no_safety_checks "$A" "{5_000L, 10_000L, 20_000L}" "{5_000L}"
mut new_event_keeps_old_check "$A" "        epoch++;" ""
mut checks_never_due "$A" "            if (t <= now) any = true;" "            if (t <= now - 1000000000L) any = true;"
mut hdr_event_any_signal "$D" "if (value != null && value.startsWith(\"13:\")) auto.hdrEvent(now);" "if (value != null) auto.hdrEvent(now);"
mut hdr_event_never "$D" "if (value != null && value.startsWith(\"13:\")) auto.hdrEvent(now);" "if (value != null && value.startsWith(\"x13:\")) auto.hdrEvent(now);"
mut single_read "$D" "if (b == null || !same(a, b)) {" "if (b == null) {"
mut no_gap "$D" "        r.pause(GAP_MS);" ""
mut newer_event_ignored "$D" "        if (auto.epoch() != ep) return;                    // a newer event came while reading: its checks decide" ""
# one write per event, refusals, read-back
mut write_not_counted "$A" "        wroteEpoch = epoch;" "        wroteEpoch = -1;"
mut refusal_not_blocked "$A" "return f != null && want.equals(f[0]) && now - (Long) f[1] < BLOCK_MS && now >= (Long) f[1];" "return false;"
mut block_forever "$A" "now - (Long) f[1] < BLOCK_MS && now >= (Long) f[1];" "now >= (Long) f[1];"
mut same_value_written "$A" "        if (want.equals(s.value)) return new Plan(null, \"same\", null, AUTO.equals(choice) ? want : null);" ""
mut readback_ignored "$A" "if (p.write.equals(readBack)) {" "if (true) {"
mut write_not_remembered "$A" "            else memory.wrote(p.slot, before, p.write);" "            else { }"
# scope
mut internal_player_written "$A" "        if (s.port <= 0) return Plan.NONE.why(\"not an HDMI input\");" ""
mut no_signal_written "$A" "        if (!s.present) return Plan.NONE.why(\"no signal\");" ""
mut game_picture_written "$A" "        if (s.game) return Plan.NONE.why(\"game picture\");" ""
mut off_switch_written "$A" "        if (!enabled) return Plan.NONE.why(\"off\");" ""
mut off_switch_never_seen "$D" "            if (sw != on) turn(sw);" ""
mut off_looked_at_all_the_time "$D" "if (on || now - lookedAt >= OFF_LOOK_MS) {" "if (true) {"
mut off_never_looked_at "$D" "if (on || now - lookedAt >= OFF_LOOK_MS) {" "if (on) {"
mut off_reads_with_nothing_to_do "$D" "(on || !auto.memory().empty())" "true"
mut off_other_slots_kept "$D" "(on || !auto.memory().empty())" "on"
mut off_still_steers "$D" "        if (!on) {
            giveBack" "        if (false) {
            giveBack"
mut choice_echo_is_a_pick "$D" "            if (!own) pickInput = val;" "            pickInput = val;"
mut choice_after_an_echo_ignored "$D" "            shownChoice = null;" ""
mut choice_unread_forgotten "$D" "            if (!choose(pick) && pickInput == null) pickInput = pick; " "            choose(pick); "
mut off_choice_not_shown "$M" "return slots.isEmpty() && inputs.isEmpty();" "return slots.isEmpty();"
mut off_gives_back_in_a_game "$A" "if (s.game || Boolean.FALSE.equals(s.switchable)) return Plan.NONE.why(\"not now\");" "if (Boolean.FALSE.equals(s.switchable)) return Plan.NONE.why(\"not now\");"
mut off_gives_back_in_boost "$A" "if (s.game || Boolean.FALSE.equals(s.switchable)) return Plan.NONE.why(\"not now\");" "if (s.game) return Plan.NONE.why(\"not now\");"
mut off_at_a_bad_moment_forgotten "$D" "        on = to;
        auto.signalEvent(r.nowMs());" "        on = to;"
mut off_before_a_start_not_marked "$D" "        if (!on) auto.memory().markSwitchedOff();" ""
mut unread_mode_written "$A" "        if (s.mode == null || s.value == null) return Plan.NONE.why(\"colour space or picture mode not read\");" ""
mut check_without_hdmi "$D" "        if (a == null || a.port <= 0 || !a.present) {" "        if (a == null) {"
# the user's value: ownership, memory, restore
mut hand_change_ignored "$A" "        memory.turnOff(mode);" ""
mut hand_change_all_modes "$A" "        memory.turnOff(mode);" "        memory.turnOff(\"movie\"); memory.turnOff(\"standard\");"
mut off_mode_still_written "$A" "        if (memory.isOff(s.mode)) return restore(s, slot, owned, now);" ""
mut own_echo_is_a_hand_change "$D" "if (val.equals(ownToken) && now - ownAt < ECHO_MS) ownToken = null;" "if (false) ownToken = null;"
mut echo_forever "$D" "if (val.equals(ownToken) && now - ownAt < ECHO_MS) ownToken = null;" "if (val.equals(ownToken)) ownToken = null;"
mut manual_not_kept "$M" "        String manual = e != null && !e[0].isEmpty() ? e[0] : before == null ? \"\" : before;" "        String manual = \"\";"
mut manual_overwritten "$M" "        String manual = e != null && !e[0].isEmpty() ? e[0] : before == null ? \"\" : before;" "        String manual = before == null ? \"\" : before;"
mut restore_over_hand_value "$A" "        if (!owned.equals(s.value)) {" "        if (false) {"
mut restore_unowned "$A" "        if (owned == null) return Plan.NONE.why(\"off for \" + s.mode);" ""
mut give_back_not_forgotten "$A" "            if (\"give back\".equals(p.why)) memory.forget(p.slot);" "            if (\"give back\".equals(p.why)) { }"
mut switch_on_keeps_off "$A" "        memory.turnOnAll();" ""
mut stop_gives_back_on_sleep "$D" "            if (on && !r.enabled()) turn(false);" "            if (on) turn(false);"
mut stop_right_after_off_gives_nothing "$D" "            if (on && !r.enabled()) turn(false);" ""
mut stop_not_marked "$D" "        auto.memory().markSwitchedOff();                  // not the sleep: the next start is a fresh one" ""
mut slot_without_hdr_type "$M" "static String slot(int port, String mode, int hdr) { return port + \".\" + safe(mode) + \".\" + hdr; }" "static String slot(int port, String mode, int hdr) { return port + \".\" + safe(mode); }"
mut slot_without_input "$M" "static String slot(int port, String mode, int hdr) { return port + \".\" + safe(mode) + \".\" + hdr; }" "static String slot(int port, String mode, int hdr) { return safe(mode) + \".\" + hdr; }"
mut stored_text_not_checked "$M" "        if (!t.matches(\"[a-z0-9_.]*\")) throw new IllegalArgumentException(t);" ""
mut slots_unbounded "$M" "        while (slots.size() > MAX_SLOTS) slots.remove(slots.keySet().iterator().next());" ""
# per input: Native for an external 3D LUT, fixed values
mut native_ext_follows_label "$A" "if (AutoColorSpace.NATIVE_EXTERNAL.equals(choice)) want = NATIVE;" "if (AutoColorSpace.NATIVE_EXTERNAL.equals(choice)) want = pick(s.hdr, s.label, s.options);"
mut fixed_follows_label "$A" "        else want = choice;" "        else want = pick(s.hdr, s.label, s.options);"
mut auto_choice_is_fixed "$A" "        else if (AUTO.equals(choice)) want = pick(s.hdr, s.label, s.options);" "        else if (AUTO.equals(choice)) want = NATIVE;"
mut choice_not_per_input "$M" "        String c = inputs.get(port);" "        String c = inputs.isEmpty() ? null : inputs.values().iterator().next();"
mut unknown_choice_kept "$A" "        for (String x : CHOICES) if (x.equals(c)) return true;" "        return true;"
mut input_port_any "$M" "if (eq != 1 || t.charAt(0) < '1' || t.charAt(0) > '4') continue;" "if (eq != 1) continue;"
mut choice_change_no_check "$D" "        auto.signalEvent(r.nowMs());
        return true;" "        return true;"
# Core's capability
mut core_any_token "$K" "if (want == null || !unit.options().contains(want)) return refused(CoreProtocol.COLORSPACE_NOT_A_VALUE);" "if (want == null) return refused(CoreProtocol.COLORSPACE_NOT_A_VALUE);"
mut core_no_read_limit "$K" "now - lastAt < unit.minMs() && (!withValue || lastValue)" "false"
mut core_limited_value_read "$K" "now - lastAt < unit.minMs() && (!withValue || lastValue)" "now - lastAt < unit.minMs()"
mut core_write_no_readback "$K" "            Map<String, Object> m = render(unit.read(true));      // the read-back: what the vendor kept" "            Map<String, Object> m = render(new Facts());"
mut core_stale_after_write "$K" "            last = null;                                          // what was read before a write is no longer true" ""
mut core_refusal_dropped "$K" "            if (why != null) return refused(why);" ""
mut core_verbs_without_row "$K" "return unit.options().isEmpty() ? new String[0]" "return false ? new String[0]"
# the lens mode (LensDispSupportColorSpace {1, 0}) and the panel's mark (colorspace.auto)
R=apps/modules/auto-colorspace/src/org/lumen/module/autocolorspace/CoreReads.java
mut lens_gate_dropped "$A" "        if (Boolean.FALSE.equals(s.switchable)) return Plan.NONE.why(\"colour space not switchable in this lens mode\");" ""
mut lens_gate_inverted "$A" "        if (Boolean.FALSE.equals(s.switchable)) return Plan.NONE.why(\"colour space not switchable in this lens mode\");" "        if (Boolean.TRUE.equals(s.switchable)) return Plan.NONE.why(\"colour space not switchable in this lens mode\");"
mut lens_unknown_blocks "$A" "        if (Boolean.FALSE.equals(s.switchable)) return Plan.NONE.why(\"colour space not switchable in this lens mode\");" "        if (!Boolean.TRUE.equals(s.switchable)) return Plan.NONE.why(\"colour space not switchable in this lens mode\");"
mut pick_kept_where_auto_steers_none "$D" "        out.pick(p.pick); " "        if (p.pick != null) out.pick(p.pick); "
mut pick_kept_without_a_signal "$D" "            if (a != null) out.pick(null); " "            "
mut pick_kept_when_refused "$D" "            out.pick(null);                                // refused" "            // refused"
mut lens_flag_not_read "$R" "m instanceof String ? (String) m : null, sw instanceof Boolean ? (Boolean) sw : null);" "m instanceof String ? (String) m : null, null);"
mut core_lens_flag_dropped "$K" "        if (f.switchable != null) m.put(CoreProtocol.KEY_SWITCHABLE, f.switchable);" ""
mut mark_not_sent "$R" "        core.call(CoreProtocol.CAP_COLOR_SPACE + \".\" + CoreProtocol.COLORSPACE_AUTO, a);" ""
mut mark_not_cleared "$R" "        a.put(CoreProtocol.KEY_VALUE, token == null ? \"\" : token);" "        a.put(CoreProtocol.KEY_VALUE, token == null ? \"bt2020\" : token);"
mut core_mark_any_token "$K" "        if (token != null && !unit.options().contains(token)) return refused(CoreProtocol.COLORSPACE_NOT_A_VALUE);" ""
mut core_mark_stale_shown "$K" "        return t != null && unit.options().contains(t) ? t : null;" "        return t;"
mut core_mark_outlives_module "$K" "        if (client != null && client.equals(autoClient)) {" "        if (false) {"
mut core_mark_any_client_gone "$K" "        if (client != null && client.equals(autoClient)) {" "        if (client != null) {"
mut core_mark_no_clear "$K" "        autoToken = token;" "        if (token != null) autoToken = token;"
mut core_auto_verb_dropped "$K" "                : new String[] {CoreProtocol.COLORSPACE_INFO, CoreProtocol.COLORSPACE_SET, CoreProtocol.COLORSPACE_AUTO};" "                : new String[] {CoreProtocol.COLORSPACE_INFO, CoreProtocol.COLORSPACE_SET};"
echo "auto-colorspace mutants: $KILLED killed, $SURVIVED survived or broken"
[ "$SURVIVED" -eq 0 ]
