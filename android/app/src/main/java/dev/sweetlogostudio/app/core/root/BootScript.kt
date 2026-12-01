package dev.sweetlogostudio.app.core.root

/**
 * The one file the app leaves on the phone to play a custom boot animation and sound. They start
 * before any app can run, so KernelSU / Magisk run this script early in each boot: it bind-mounts
 * the composed zip over the ROM's, in memory only. Applying writes it; turning both off deletes it.
 *
 * It also logs every boot to the studio log with timestamps and uptime, and saves what is needed to
 * explain a failed or repeated boot: the boot reason, the previous boot's kernel log (pstore), and
 * after startup the boot animation's own logcat lines and SELinux denials.
 */
internal object BootScript {
    const val PATH = "/data/adb/post-fs-data.d/sweet_logo_studio_bootanim.sh"

    /** Increment when the script changes; the app reinstalls an older one on start. */
    const val VERSION = 2

    /** Every place a ROM may read its boot animation from; each one that exists gets the mount. */
    val TARGETS = listOf(
        "/apex/com.android.bootanimation/etc/bootanimation.zip",
        "/product/media/bootanimation.zip",
        "/product/media/bootanimation-dark.zip",
        "/system_ext/media/bootanimation.zip",
        "/oem/media/bootanimation.zip",
        "/system/media/bootanimation.zip",
        "/system/media/bootanimation-dark.zip",
        "/data/system/theme/boots/bootanimation.zip",
    )

    // Written with § for the shell's dollar sign so Kotlin leaves it alone.
    val text: String = ("#!/system/bin/sh\n" + """
        # sweet_logo_studio boot script v$VERSION
        D=${RootEngine.DATA_DIR}
        L=§D/logs/studio.log
        B=§D/logs/boots
        C=§D/anims/boot_count
        mkdir -p §D/logs §B 2>/dev/null
        up() { cut -d' ' -f1 /proc/uptime; }
        log() { echo "§(date '+%Y-%m-%d %H:%M:%S.000 %z') §1/boot   [up §(up)s] §2" >> "§L"; }
        sz=§(stat -c %s "§L" 2>/dev/null || echo 0)
        [ "§sz" -gt 1048576 ] && mv -f "§L" "§L.1"

        stamp=§(date '+%Y%m%d_%H%M%S')
        dir=§B/§stamp
        mkdir -p "§dir"
        n=§(ls -1 "§B" | wc -l)
        [ "§n" -gt 6 ] && ls -1 "§B" | sort | head -n §((n - 6)) | while read -r old; do rm -rf "§B/§old"; done

        log I "==== boot start: post-fs-data, script v$VERSION, kernel §(uname -r), selinux §(getenforce 2>/dev/null)"
        log I "boot reason (why this boot happened): ro.boot.bootreason=§(getprop ro.boot.bootreason) bootmode=§(getprop ro.bootmode) slot=§(getprop ro.boot.slot_suffix)"
        # pstore holds the kernel log of the previous boot; after a crash or a sudden power-off it shows why.
        if [ -d /sys/fs/pstore ] && [ -n "§(ls /sys/fs/pstore 2>/dev/null)" ]; then
          mkdir -p "§dir/pstore" && cp -f /sys/fs/pstore/* "§dir/pstore/" 2>/dev/null
          log I "saved previous boot's kernel log (pstore: §(ls /sys/fs/pstore | tr '\n' ' ')) to §dir/pstore"
        else
          log I "no pstore records from the previous boot"
        fi
        cat /proc/cmdline 2>/dev/null | tr ' ' '\n' | grep -iE 'reason|bootmode|androidboot.mode|warm|panic' > "§dir/cmdline.txt"

        cnt=§(cat "§C" 2>/dev/null); case "§cnt" in ''|*[!0-9]*) cnt=0 ;; esac
        cnt=§((cnt + 1)); echo "§cnt" > "§C"
        (
          w=0
          until [ "§(getprop sys.boot_completed)" = 1 ]; do sleep 2; w=§((w + 2)); [ §w -ge 900 ] && break; done
          if [ "§(getprop sys.boot_completed)" = 1 ]; then
            echo 0 > "§C"
            log I "boot completed. bootanim: state=§(getprop init.svc.bootanim) exit=§(getprop service.bootanim.exit) play_sound=§(getprop persist.sys.bootanim.play_sound) sys.boot.reason=§(getprop sys.boot.reason) last=§(getprop sys.boot.reason.last)"
          else
            log E "boot did not complete within 15 minutes"
          fi
          logcat -d -b main,system,crash -v threadtime 2>/dev/null | grep -iE 'bootanim|BootAnimation|audioplay|SurfaceFlinger.*boot|SweetLogo' | tail -n 400 > "§dir/bootanim_logcat.txt"
          logcat -d -b crash -v threadtime 2>/dev/null | tail -n 300 > "§dir/crash_logcat.txt"
          dmesg 2>/dev/null | grep -iE 'bootanim|avc: +denied|init: .*(reboot|shutdown|bootanim)' | tail -n 200 > "§dir/dmesg.txt"
          getprop | grep -iE 'boot|reason|bootanim|shutdown' > "§dir/props.txt"
          den=§(grep -c 'avc: *denied.*bootanim' "§dir/dmesg.txt" 2>/dev/null)
          log I "saved boot evidence to §dir (bootanim logcat §(wc -l < "§dir/bootanim_logcat.txt") lines, selinux denials for bootanim: §{den:-0})"
          S=/data/media/0/SweetLogoStudio/logs
          mkdir -p §S && cp -f "§L" §S/studio.log && chown -R 1023:1023 /data/media/0/SweetLogoStudio 2>/dev/null
          chmod 664 §S/studio.log 2>/dev/null
        ) </dev/null >/dev/null 2>&1 &

        id=§(sed -n 's/^bootanim_active=//p' "§D/state.prop" 2>/dev/null)
        snd=§(sed -n 's/^bootsound_active=//p' "§D/state.prop" 2>/dev/null)
        Z=§D/active/bootanimation.zip
        if [ ! -f "§Z" ]; then
          case "§id" in ''|*[!A-Za-z0-9_]*) log I "no custom animation or sound set: ROM default"; exit 0 ;; esac
          Z=§D/anims/§id/bootanimation.zip
        fi
        [ -f "§Z" ] || { log W "zip to mount is missing: §Z"; exit 0; }
        if [ "§cnt" -gt 2 ]; then
          log W "SKIPPED mount: §((cnt - 1)) boots in a row did not finish (bootloop guard). It re-arms once this boot finishes."
          exit 0
        fi
        magic=§(head -c 4 "§Z" | od -An -tx1 | tr -d ' \n')
        [ "§magic" = 504b0304 ] || { log E "not mounting §Z: not a zip (starts with §magic)"; exit 0; }

        chcon u:object_r:system_file:s0 "§Z" 2>/dev/null
        chmod 644 "§Z"
        done_list=
        for t in ${TARGETS.joinToString(" ")}; do
          [ -f "§t" ] && [ ! -L "§t" ] || continue
          if grep -q " §t " /proc/self/mountinfo; then done_list="§done_list §t(already)"; continue; fi
          if err=§(mount -o bind "§Z" "§t" 2>&1); then
            done_list="§done_list §t"
          else
            log E "mount on §t failed: §err"
          fi
        done
        [ -n "§done_list" ] || { log E "no boot animation path found to mount over"; exit 0; }
        state=§(getprop init.svc.bootanim)
        [ "§state" = running ] && setprop ctl.restart bootanim
        msg="mounted §Z (anim=§{id:-stock} sound=§{snd:-none} §(stat -c %s "§Z") bytes, attempt §cnt) on:§done_list"
        echo "§msg" > "§D/anims/last_boot.txt"
        log I "§msg"
        exit 0
    """.trimIndent() + "\n").replace('§', '$')
}
