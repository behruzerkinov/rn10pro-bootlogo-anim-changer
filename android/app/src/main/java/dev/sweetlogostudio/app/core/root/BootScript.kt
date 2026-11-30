package dev.sweetlogostudio.app.core.root

/**
 * The one file the app leaves on the phone to play a custom boot animation. The animation starts
 * before any app can run, so KernelSU / Magisk run this script early in each boot: it bind-mounts the
 * chosen file over the ROM's, in memory only. Applying writes it; turning the animation off deletes it.
 */
internal object BootScript {
    const val PATH = "/data/adb/post-fs-data.d/sweet_logo_studio_bootanim.sh"

    /** boot_count stops the mount after two boots that never completed, so a bad file can't loop. */
    val text = "#!/system/bin/sh\n" + """
        D=${RootEngine.DATA_DIR}
        id=${'$'}(sed -n 's/^bootanim_active=//p' "${'$'}D/state.prop" 2>/dev/null)
        case "${'$'}id" in ''|*[!A-Za-z0-9_]*) exit 0 ;; esac
        Z=${'$'}D/anims/${'$'}id/bootanimation.zip
        [ -f "${'$'}Z" ] || exit 0
        C=${'$'}D/anims/boot_count
        cnt=${'$'}(cat "${'$'}C" 2>/dev/null); case "${'$'}cnt" in ''|*[!0-9]*) cnt=0 ;; esac
        cnt=${'$'}((cnt + 1)); echo "${'$'}cnt" > "${'$'}C"
        (
          until [ "${'$'}(getprop sys.boot_completed)" = 1 ]; do sleep 5; done
          echo 0 > "${'$'}C"
        ) >/dev/null 2>&1 &
        [ "${'$'}cnt" -gt 2 ] && exit 0
        for t in /apex/com.android.bootanimation/etc/bootanimation.zip /product/media/bootanimation.zip /oem/media/bootanimation.zip /system/media/bootanimation.zip; do
          [ -f "${'$'}t" ] && break
          t=
        done
        [ -n "${'$'}t" ] || exit 0
        chcon u:object_r:system_file:s0 "${'$'}Z" 2>/dev/null
        mount -o bind "${'$'}Z" "${'$'}t" || exit 0
        dark=${'$'}{t%/*}/bootanimation-dark.zip
        [ -f "${'$'}dark" ] && [ ! -L "${'$'}dark" ] && mount -o bind "${'$'}Z" "${'$'}dark"
        state=${'$'}(getprop init.svc.bootanim)
        [ "${'$'}state" = running ] && setprop ctl.restart bootanim
        msg="mounted ${'$'}id on ${'$'}t (${'$'}{state:-not_running})"
        echo "${'$'}msg" > "${'$'}D/anims/last_boot.txt"
        echo "${'$'}(date '+%Y-%m-%d %H:%M:%S') post-fs-data: ${'$'}msg" >> "${'$'}D/logs/studio.log"
        exit 0
    """.trimIndent() + "\n"
}
