# YamlMessageAPI

[![Java Version](https://img.shields.io/badge/Java-25%2B-blue.svg)](https://www.oracle.com/java/)
[![Paper API](https://img.shields.io/badge/Paper-26.4-gold.svg)](https://papermc.io/)
[![CodeMC](https://img.shields.io/badge/Repository-CodeMC-blue.svg)](https://repo.codemc.io/repository/maven-public/)
[![License](https://img.shields.io/badge/License-MIT-green.svg)](LICENSE)

**YamlMessageAPI** is a lightweight, high-performance, and fail-safe Java library designed for Minecraft (Paper/Bukkit) plugins. It allows developers to parse rich, multi-component message payloads from YAML configuration files into strongly-typed, immutable `YamlMessage` objects using **Adventure** and **MiniMessage**.

---

## 🌟 Key Features

* **Lazy MiniMessage Resolution:** Raw MiniMessage text strings are stored in memory and deserialized into Adventure `Component`s only when dispatched or explicitly requested.
* **TagResolver / Placeholder Integration:** Inject dynamic placeholders (e.g. `Placeholder.parsed()`, `Placeholder.component()`, or MiniPlaceholders) seamlessly at dispatch time without tight coupling.
* **Multi-Component Payloads:** Single YAML nodes can simultaneously trigger chat lines, action bars, title/subtitle displays, and sound effects.
* **Flexible YAML Schemas:** Supports simple string shorthands, string lists, and full nested configuration sections.
* **Fail-Safe & Resilient:** Gracefully handles missing keys, malformed numbers, invalid sound keys/sources, and null values without throwing exceptions or breaking message delivery.
* **Offline Player Handling:** Safe dispatching to `OfflinePlayer` instances with automatic online checks.
* **Chat Prefix Support:** Dynamically prepend custom prefix markup to chat lines during dispatch.
* **Zero Runtime Overhead:** Minimal object allocation and lazy evaluation ensure maximum performance in high-throughput Minecraft servers.

---

## 📋 YAML Configuration Guide & Examples

`YamlMessageAPI` accepts multiple YAML structures ranging from ultra-simple string shorthands to full multi-component configurations.

### 1. Chat Line Shorthand (Single String)
A single string under a config node is parsed directly as a single chat line:

```yaml
welcome-message: "<gradient:green:blue>Welcome back to the server, <player>!</gradient>"
```

### 2. Chat List Shorthand (List of Strings)
A YAML list of strings is parsed as multi-line chat output:

```yaml
server-rules:
  - "<gold><bold>SERVER RULES</bold></gold>"
  - "<yellow>1. Be respectful to all players."
  - "<yellow>2. No griefing or cheating."
```

### 3. Full Multi-Component Configuration
Combine chat lines, action bar text, titles, subtitles, and sound effects under a single YAML configuration section:

```yaml
boss-kill-reward:
  # Chat lines (supports single string or list of strings; key 'chat' or 'chats')
  chat:
    - "<gradient:red:gold><bold>BOSS SLAIN!</bold></gradient>"
    - "<gray>You received <white>100x Gems</white> and <green>5,000 XP</green>."
  
  # Action bar message (key 'actionbar' or 'action-bar')
  actionbar: "<green>+100 Gems <gray>| <green>+5,000 XP"
  
  # Title & Subtitle configuration
  title:
    title: "<gold><bold>VICTORY!</bold></gold>"
    subtitle: "<gray>The Ender Dragon has been slain."
    fade-in: 10   # in ticks (1 tick = 50ms, default: 10)
    stay: 60      # in ticks (default: 40)
    fade-out: 20  # in ticks (default: 10)
  
  # Sound configuration (supports CSV string or nested object)
  sound: "ui.toast.challenge_complete,1.0,1.2,master"
```

### 4. Sound Configuration Formats

Sounds can be defined as CSV strings, detailed YAML maps, or lists of sounds:

#### CSV String Format (`type[,volume[,pitch[,source[,seed]]]]`)
```yaml
# Syntax: "sound_key,volume,pitch,source,seed"
join-sound: "entity.experience_orb.pickup,1.0,1.5,player"
death-sound: "entity.ender_dragon.death,0.8,1.0,master,123456789"
```

#### Detailed Object / Map Format
```yaml
reward-sound:
  type: "entity.player.levelup"  # key/type/name (defaults namespace to 'minecraft:')
  volume: 1.0                    # float (default: 1.0)
  pitch: 1.2                     # float (default: 1.0)
  source: "PLAYER"               # MASTER, MUSIC, RECORD, WEATHER, BLOCK, HOSTILE, NEUTRAL, PLAYER, AMBIENT, VOICE, UI
  seed: 98765                    # optional long seed
```

#### Multiple Sounds List Format
```yaml
level-up:
  sounds:
    - "entity.player.levelup,1.0,1.0"
    - type: "ui.toast.challenge_complete"
      volume: 0.8
      pitch: 1.4
      source: "MASTER"
```

### 5. Title Configuration Formats

#### Title String Shorthand
```yaml
alert-title:
  title: "<red><bold>WARNING!</bold></red>"
```

#### Flat Object Format
```yaml
broadcast-title:
  title: "<gold>EVENT STARTED</gold>"
  subtitle: "<yellow>Join at /event"
  fadein: 10
  stay: 50
  fadeout: 10
```

#### Nested Fade Section Format
```yaml
quest-complete-title:
  main: "<green>QUEST COMPLETE!</green>"
  sub: "<gray>Talk to the NPC for your reward."
  fade:
    in: 5
    stay: 60
    out: 15
```

---

## 💻 API Usage & Developer Examples

### 1. Parsing a Message from YAML Config

Use `YamlMessage.parse(Object)` to convert any raw configuration node from Bukkit's `ConfigurationSection.get()`:

```java
import me.usainsrht.yamlmessage.YamlMessage;
import org.bukkit.configuration.file.FileConfiguration;

FileConfiguration config = plugin.getConfig();

// Parse message from config section or raw node
YamlMessage welcomeMessage = YamlMessage.parse(config.get("welcome-message"));
YamlMessage rewardMessage  = YamlMessage.parse(config.get("boss-kill-reward"));

// Create custom messages programmatically
YamlMessage simpleMessage  = YamlMessage.chat("<red>Server restarting...");
YamlMessage emptyMessage   = YamlMessage.empty();
```

### 2. Dispatching Messages to Players / Audiences

Dispatch messages directly to Adventure `Audience` objects or Bukkit `Player` / `OfflinePlayer` instances:

```java
import net.kyori.adventure.audience.Audience;
import org.bukkit.entity.Player;
import org.bukkit.OfflinePlayer;

Player player = ...;

// Send without placeholders
rewardMessage.send(player);

// Send to any Adventure Audience (e.g. Console, World, Server)
Audience console = plugin.getServer().getConsoleSender();
rewardMessage.send(console);

// Safe send to OfflinePlayer (silently ignores if player is offline)
OfflinePlayer offlinePlayer = ...;
rewardMessage.send(offlinePlayer);
```

### 3. Using Placeholders & TagResolvers

Inject dynamic values using Adventure's `TagResolver` or `Placeholder` helper at dispatch time:

```java
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.entity.Player;

Player player = ...;

// Define dynamic tag resolvers
TagResolver resolvers = TagResolver.resolver(
    Placeholder.parsed("player", player.getName()),
    Placeholder.parsed("coins", String.valueOf(100)),
    Placeholder.component("rank", player.teamDisplayName())
);

// Send message resolving <player>, <coins>, and <rank>
welcomeMessage.send(player, resolvers);
```

### 4. Sending Messages with a Global Chat Prefix

Prepend a common plugin prefix to all chat lines in the payload:

```java
String prefix = "<dark_gray>[<gradient:blue:light_purple>MyPlugin</gradient>]</dark_gray> ";

// Sends chat lines with prefix attached, while actionbar, title, and sounds remain unchanged
rewardMessage.send(player, prefix, resolvers);
```

### 5. Accessing & Deserializing Components Directly

If you need to inspect raw payload data or extract deserialized Adventure components manually:

```java
// Check if message payload contains any executable components
if (rewardMessage.isEmpty()) {
    return;
}

// Access raw stored strings / data models
List<String> rawChatLines = rewardMessage.chat();
String rawActionBar       = rewardMessage.actionbar();
TitleData titleData       = rewardMessage.title();
List<SoundData> sounds    = rewardMessage.sounds();

// Eagerly deserialize components with optional TagResolvers
Component firstLine      = rewardMessage.firstChatComponent(resolvers);
List<Component> allChat  = rewardMessage.chatComponents(resolvers);
Component actionBarComp  = rewardMessage.actionbarComponent(resolvers);

// Build Adventure Title or Sound directly from models
if (titleData != null) {
    net.kyori.adventure.title.Title adventureTitle = titleData.toTitle(resolvers);
}

if (sounds != null) {
    for (SoundData soundData : sounds) {
        net.kyori.adventure.sound.Sound adventureSound = soundData.toSound();
        if (adventureSound != null) {
            player.playSound(adventureSound);
        }
    }
}
```

### 6. Broadcasting Once vs. Sending Per-Audience Messages

Choose between parsing shared placeholders once for everyone or resolving placeholders separately per recipient:

```java
import me.usainsrht.yamlmessage.ResolvedYamlMessage;
import org.bukkit.Bukkit;

TagResolver sharedResolvers = Placeholder.parsed("server", "Survival");

// Option 1: Parse once and send the exact same components to all recipients
rewardMessage.send(Bukkit.getOnlinePlayers(), sharedResolvers);

// Option 2: Pre-resolve once into an immutable payload for repeated dispatches
ResolvedYamlMessage resolved = rewardMessage.resolve(sharedResolvers);
resolved.send(Bukkit.getOnlinePlayers());

// Option 3: Resolve per-audience placeholders via a callback (combined with shared resolvers)
welcomeMessage.sendEach(
    Bukkit.getOnlinePlayers(),
    player -> Placeholder.unparsed("player", player.getName()),
    sharedResolvers
);

// Option 4: Resolve separately per audience using Pointered target-aware resolvers (e.g. MiniPlaceholders)
welcomeMessage.sendEach(Bukkit.getOnlinePlayers(), MiniPlaceholders.audiencePlaceholders());
```

---

## 📦 How to Add YamlMessageAPI to Your Plugin

`YamlMessageAPI` is hosted on **CodeMC Repository**:
- **Repository URL:** `https://repo.codemc.io/repository/maven-public/`
- **GroupId:** `me.usainsrht`
- **ArtifactId:** `YamlMessageAPI`
- **Version:** `1.1.0`

---

### Option A: Shade + Relocate (Recommended for Cross-Platform & Universal Compatibility)

Shading bundles `YamlMessageAPI` directly into your plugin's final `.jar` file. **Relocation** renames the package paths to prevent class loading conflicts with other plugins using different versions of `YamlMessageAPI`.

#### Maven (`pom.xml`)

1. **Add CodeMC Repository & Dependency:**

```xml
<repositories>
    <repository>
        <id>codemc-repo</id>
        <url>https://repo.codemc.io/repository/maven-public/</url>
    </repository>
</repositories>

<dependencies>
    <dependency>
        <groupId>me.usainsrht</groupId>
        <artifactId>YamlMessageAPI</artifactId>
        <version>1.1.0</version>
        <scope>compile</scope>
    </dependency>
</dependencies>
```

2. **Configure Maven Shade Plugin with Relocation:**

```xml
<build>
    <plugins>
        <plugin>
            <groupId>org.apache.maven.plugins</groupId>
            <artifactId>maven-shade-plugin</artifactId>
            <version>3.6.2</version>
            <executions>
                <execution>
                    <phase>package</phase>
                    <goals>
                        <goal>shade</goal>
                    </goals>
                    <configuration>
                        <createDependencyReducedPom>false</createDependencyReducedPom>
                        <relocations>
                            <relocation>
                                <pattern>me.usainsrht.yamlmessage</pattern>
                                <!-- Relocate to your plugin's internal package -->
                                <shadedPattern>com.yourdomain.yourplugin.libs.yamlmessage</shadedPattern>
                            </relocation>
                        </relocations>
                    </configuration>
                </execution>
            </executions>
        </plugin>
    </plugins>
</build>
```

---

#### Gradle (Kotlin DSL - `build.gradle.kts`)

```kotlin
plugins {
    java
    id("com.gradleup.shadow") version "8.3.5"
}

repositories {
    mavenCentral()
    maven("https://repo.codemc.io/repository/maven-public/")
}

dependencies {
    implementation("me.usainsrht:YamlMessageAPI:1.1.0")
}

tasks.shadowJar {
    // Relocate YamlMessageAPI package into your plugin's package space
    relocate("me.usainsrht.yamlmessage", "com.yourdomain.yourplugin.libs.yamlmessage")
}
```

---

#### Gradle (Groovy DSL - `build.gradle`)

```groovy
plugins {
    id 'java'
    id 'com.gradleup.shadow' version '8.3.5'
}

repositories {
    mavenCentral()
    maven { url 'https://repo.codemc.io/repository/maven-public/' }
}

dependencies {
    implementation 'me.usainsrht:YamlMessageAPI:1.1.0'
}

shadowJar {
    relocate 'me.usainsrht.yamlmessage', 'com.yourdomain.yourplugin.libs.yamlmessage'
}
```

---

### Option B: Via Paper Library Loader (Paper 1.19.3+)

Paper introduced a modern runtime library loading framework (powered by Apache Maven Resolver / Aether) that dynamically fetches required dependencies directly into the server's `libraries/` directory when the server boots.

#### 🧠 How Paper's Library Loader Works Under the Hood

1. **Bootstrap Resolution Phase:** When a Paper server initializes plugins, it reads `paper-plugin.yml` long before your plugin's `onEnable()` or `onLoad()` methods execute.
2. **Runtime Dependency Fetching:** Paper uses an embedded Maven resolver engine (`MavenLibraryResolver`) to connect to designated remote Maven repositories, resolve transitive dependencies, and download required `.jar` files into the server's global `libraries/` folder.
3. **Classloader Isolation:** Downloaded libraries are injected into an isolated plugin library classloader (`PaperPluginClassLoader`). This avoids shading, prevents JAR bloat, saves bandwidth, and eliminates duplicate library classes across multiple plugins.

---

#### Implementing `PluginLoader` with `MavenLibraryResolver` (CodeMC Setup)

Because `YamlMessageAPI` is hosted on **CodeMC** (a custom Maven repository), you use Paper's `PluginLoader` API to register the repository URL and artifact coordinates.

##### 1. Define `loader` in `paper-plugin.yml`

Point the `loader` directive to your custom loader class:

```yaml
name: YourPlugin
version: '1.0.0'
main: com.yourdomain.yourplugin.YourPlugin
loader: com.yourdomain.yourplugin.YourPluginLoader
api-version: '26.4'
```

##### 2. Create the `PluginLoader` Implementation Class

Implement `io.papermc.paper.plugin.loader.PluginLoader` and configure `MavenLibraryResolver`:

```java
package com.yourdomain.yourplugin;

import io.papermc.paper.plugin.loader.PluginClasspathBuilder;
import io.papermc.paper.plugin.loader.PluginLoader;
import io.papermc.paper.plugin.loader.library.impl.MavenLibraryResolver;
import org.eclipse.aether.artifact.DefaultArtifact;
import org.eclipse.aether.graph.Dependency;
import org.eclipse.aether.repository.RemoteRepository;
import org.jetbrains.annotations.NotNull;

public class YourPluginLoader implements PluginLoader {

    @Override
    public void classloader(@NotNull PluginClasspathBuilder classpathBuilder) {
        MavenLibraryResolver resolver = new MavenLibraryResolver();

        // 1. Add CodeMC Remote Repository
        resolver.addRepository(new RemoteRepository.Builder(
                "codemc-repo",
                "default",
                "https://repo.codemc.io/repository/maven-public/"
        ).build());

        // 2. Declare YamlMessageAPI dependency
        resolver.addDependency(new Dependency(
                new DefaultArtifact("me.usainsrht:YamlMessageAPI:1.1.0"),
                null
        ));

        // 3. Inject library into the Paper plugin classpath
        classpathBuilder.addLibrary(resolver);
    }
}
```

> [!NOTE]
> When using Paper's Library Loader, your plugin JAR remains lightweight (~a few KB), and Paper automatically manages dependency downloading, caching, and classloading at server startup!

---

## 🤝 Contributing

Contributions to **YamlMessageAPI** are welcome! Follow these steps to contribute:

1. **Fork the Repository:** Create a personal copy of the repository on GitHub.
2. **Clone & Setup:**
   ```bash
   git clone https://github.com/usainsrht/YamlMessageAPI.git
   cd YamlMessageAPI
   ```
3. **Create a Feature Branch:**
   ```bash
   git checkout -b feature/my-new-feature
   ```
4. **Code Guidelines:**
   * Maintain zero-throw fail-safe design principles (handle nulls and parsing errors gracefully).
   * Ensure immutable records/classes for model representations (`YamlMessage`, `SoundData`, `TitleData`).
   * Preserve compatibility with Java 25+ and Paper 26.4+.
5. **Build & Test:**
   Verify your code builds cleanly without errors:
   ```bash
   mvn clean package
   ```
6. **Submit a Pull Request:** Open a PR against the `main` branch with a clear description of your changes.

---

## 📄 License

This project is licensed under the [MIT License](LICENSE).
