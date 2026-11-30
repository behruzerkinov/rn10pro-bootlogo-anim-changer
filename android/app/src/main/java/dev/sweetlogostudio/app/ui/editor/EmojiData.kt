package dev.sweetlogostudio.app.ui.editor

/** One tab of the sticker grid. */
internal class EmojiCategory(val name: String, list: String) {
    val emoji: List<String> = list.split(' ').filter { it.isNotBlank() }
}

internal val EmojiCategories: List<EmojiCategory> = listOf(
    EmojiCategory(
        "Smileys",
        "😀 😃 😄 😁 😆 😅 😂 🤣 😊 😇 🙂 🙃 😉 😌 😍 🥰 😘 😗 😋 😛 😜 🤪 😝 🤑 🤗 🤭 🤫 🤔 🤐 🤨 😐 😑 😶 😏 😒 🙄 😬 " +
            "😮‍💨 🤥 😔 😪 🤤 😴 😷 🤒 🤕 🤢 🤮 🥵 🥶 🥴 😵 🤯 🤠 🥳 😎 🤓 🧐 😕 🙁 😮 😯 😲 😳 🥺 😦 😨 😰 😥 😢 😭 😱 😖 " +
            "😣 😞 😓 😩 😫 🥱 😤 😡 😠 🤬 😈 👿 💀 💩 🤡 👹 👻 👽 👾 🤖 🫠 🫡",
    ),
    EmojiCategory(
        "Gestures",
        "👋 🤚 🖐️ ✋ 🖖 👌 🤌 🤏 ✌️ 🤞 🤟 🤘 🤙 👈 👉 👆 👇 ☝️ 👍 👎 ✊ 👊 🤛 🤜 👏 🙌 👐 🤲 🤝 🙏 ✍️ 💅 🤳 💪 🦾 " +
            "🫶 🫰 👀 👁️ 🧠 🫀 👄 🗣️ 👤 🕺 💃 🚶 🏃 🧘",
    ),
    EmojiCategory(
        "Hearts",
        "❤️ 🧡 💛 💚 💙 💜 🤎 🖤 🤍 🩷 🩵 🩶 💔 ❣️ 💕 💞 💓 💗 💖 💘 💝 💟 ♥️ 💌 💋 💯 💢 💥 💫 💦 💨 💬 💭 ⭐ 🌟 ✨ ⚡ 🔥 🎉 🎊",
    ),
    EmojiCategory(
        "Animals",
        "🐶 🐱 🐭 🐹 🐰 🦊 🐻 🐼 🐨 🐯 🦁 🐮 🐷 🐸 🐵 🙈 🙉 🙊 🐔 🐧 🐦 🐤 🦆 🦅 🦉 🦇 🐺 🐗 🐴 🦄 🐝 🐛 🦋 🐌 🐞 🐜 " +
            "🕷️ 🦂 🐢 🐍 🦎 🦖 🦕 🐙 🦑 🦐 🦀 🐠 🐟 🐬 🐳 🦈 🐊 🐅 🦓 🐘 🦒 🦘 🐇 🐈 🐕 🐉 🌵 🎄 🌲 🌴 🌱 🍀 🍁 🌹 🌺 🌸 🌻",
    ),
    EmojiCategory(
        "Food",
        "🍏 🍎 🍐 🍊 🍋 🍌 🍉 🍇 🍓 🫐 🍒 🍑 🥭 🍍 🥥 🥝 🍅 🥑 🍆 🥔 🥕 🌽 🌶️ 🥒 🥦 🍄 🥜 🍞 🥐 🥖 🥨 🧀 🥚 🍳 🥞 🧇 " +
            "🥓 🍔 🍟 🍕 🌭 🥪 🌮 🌯 🥗 🍝 🍜 🍲 🍛 🍣 🍱 🥟 🍤 🍙 🍚 🍦 🍩 🍪 🎂 🍰 🧁 🍫 🍬 🍭 🍯 ☕ 🍵 🧋 🥤 🍺 🍷 🍸 🍹",
    ),
    EmojiCategory(
        "Activity",
        "⚽ 🏀 🏈 ⚾ 🥎 🎾 🏐 🏉 🎱 🏓 🏸 🏒 🏏 ⛳ 🏹 🎣 🥊 🥋 🛹 ⛸️ 🎿 🏂 🏋️ 🤸 🏄 🏊 🚴 🏆 🥇 🥈 🥉 🏅 🎖️ 🎗️ 🎫 🎪 " +
            "🎭 🎨 🎬 🎤 🎧 🎼 🎹 🥁 🎷 🎺 🎸 🎻 🎲 ♟️ 🎯 🎳 🎮 🕹️ 🎰 🧩",
    ),
    EmojiCategory(
        "Travel",
        "🚗 🚕 🚙 🏎️ 🚓 🚑 🚒 🚚 🚜 🏍️ 🛵 🚲 🚂 🚆 🚇 ✈️ 🛫 🚀 🛸 🚁 ⛵ 🚤 🚢 ⚓ ⛽ 🚦 🗺️ 🗽 🗼 🏰 🏯 🎡 🎢 ⛲ 🏖️ 🏝️ " +
            "🏜️ 🌋 ⛰️ 🏔️ 🗻 🏕️ 🏠 🏢 🌃 🌆 🌇 🌉 🌌 🌠 🎆 🌅 🌄 🌈 ☀️ 🌤️ ⛅ 🌧️ ⛈️ ❄️ ☃️ 🌊 🌙 🌍 🌎 🌏 🪐",
    ),
    EmojiCategory(
        "Objects",
        "⌚ 📱 💻 ⌨️ 🖥️ 💽 💾 📷 📸 📹 🎥 📞 ☎️ 📺 📻 🧭 ⏰ ⌛ 🔋 🔌 💡 🔦 🕯️ 💸 💵 🪙 💎 ⚖️ 🧰 🔧 🔨 ⚙️ 🧲 🔫 💣 🗡️ " +
            "⚔️ 🛡️ 🔮 🧿 💊 🧬 🌡️ 🎁 🎈 🎀 🪄 👑 🎩 🎓 🧢 👓 🕶️ 👟 🔑 🗝️ 🔒 🔓 📌 📎 ✂️ 📖 📚 ✏️ 🖊️ 🖌️ 🔍",
    ),
    EmojiCategory(
        "Symbols",
        "✅ ❌ ❓ ❗ ‼️ ⁉️ ⚠️ 🚫 ⛔ ♻️ ✳️ ❇️ ✴️ 🔱 ⚜️ ☮️ ✝️ ☪️ 🕉️ ☸️ ✡️ ☯️ ♾️ ©️ ®️ ™️ ➕ ➖ ➗ ✖️ 💲 ➡️ ⬅️ ⬆️ ⬇️ " +
            "↗️ ↘️ 🔄 ▶️ ⏸️ ⏹️ ⏺️ ⏭️ 🔴 🟠 🟡 🟢 🔵 🟣 ⚫ ⚪ 🟥 🟦 ⬛ ⬜ 🔶 🔷 🔺 🔻 💠 🔘 🏁 🚩 🏴 🏳️ ♠️ ♣️ ♦️ 🎵 🎶 🔔 🔕 💤",
    ),
)

/** Longest text accepted as one sticker, in UTF-16 units. */
private const val STICKER_MAX = 32

/** What the keyboard field adds: trimmed, bounded, never cut through a surrogate pair. */
fun cleanSticker(input: String): String {
    val trimmed = input.trim()
    if (trimmed.length <= STICKER_MAX) return trimmed
    val end = if (Character.isHighSurrogate(trimmed[STICKER_MAX - 1])) STICKER_MAX - 1 else STICKER_MAX
    return trimmed.substring(0, end)
}
