package dev.tim9h.swtor.parser.utils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

public final class CombatLogDirectoryResolver {

	private static final Logger LOGGER = LogManager.getLogger(CombatLogDirectoryResolver.class);

	private static final Pattern DOCUMENTS_ENTRY = Pattern.compile("^XDG_DOCUMENTS_DIR=(.*)$");

	private static final Pattern WINDOWS_DOCUMENTS_ENTRY = Pattern
			.compile("(?m)^\\s*Personal\\s+REG_(?:EXPAND_)?SZ\\s+(.+?)\\s*$");

	public Path defaultCombatLogsDirectory() {
		var environment = System.getenv();
		var operatingSystem = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
		var home = userHome(environment, operatingSystem);
		var documents = documentsDirectory(home, environment, operatingSystem);
		return documents.resolve("Star Wars - The Old Republic").resolve("CombatLogs");
	}

	private Path userHome(Map<String, String> environment, String operatingSystem) {
		if (operatingSystem.contains("win")) {
			var profile = environment.get("USERPROFILE");
			if (profile != null && !profile.isBlank()) {
				return Path.of(profile).toAbsolutePath().normalize();
			}
		}
		return Path.of(System.getProperty("user.home")).toAbsolutePath().normalize();
	}

	private Path documentsDirectory(Path home, Map<String, String> environment, String operatingSystem) {
		if (operatingSystem.contains("linux")) {
			var configuredDirectory = environment.get("XDG_DOCUMENTS_DIR");
			if (configuredDirectory != null && !configuredDirectory.isBlank()) {
				return resolveConfiguredPath(configuredDirectory, home);
			}
			var userDirectories = environment.get("XDG_CONFIG_HOME");
			var configDirectory = userDirectories == null || userDirectories.isBlank()
					? home.resolve(".config")
					: resolveConfiguredPath(userDirectories, home);
			var userDirectoriesFile = configDirectory.resolve("user-dirs.dirs");
			if (Files.isRegularFile(userDirectoriesFile)) {
				try {
					for (var line : Files.readAllLines(userDirectoriesFile)) {
						var matcher = DOCUMENTS_ENTRY.matcher(line.trim());
						if (matcher.matches()) {
							return resolveConfiguredPath(unquote(matcher.group(1)), home);
						}
					}
				} catch (IOException exception) {
					LOGGER.debug("Unable to read XDG user-directory settings; using the conventional fallback",
							exception);
				}
			}
		}

		if (operatingSystem.contains("win")) {
			var configuredDocuments = windowsDocumentsDirectory(home, environment);
			if (configuredDocuments != null) {
				return configuredDocuments;
			}
			var oneDrive = environment.get("OneDrive");
			if (oneDrive != null && !oneDrive.isBlank()) {
				var oneDriveDocuments = Path.of(oneDrive).resolve("Documents");
				if (Files.isDirectory(oneDriveDocuments)) {
					return oneDriveDocuments;
				}
			}
		}
		return home.resolve("Documents");
	}

	private Path windowsDocumentsDirectory(Path home, Map<String, String> environment) {
		Process process = null;
		try {
			process = new ProcessBuilder("reg.exe", "query",
					"HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Explorer\\User Shell Folders",
					"/v", "Personal").redirectErrorStream(true).start();
			if (!process.waitFor(2, TimeUnit.SECONDS)) {
				process.destroyForcibly();
				LOGGER.debug("Timed out reading the Windows Documents folder setting; using a fallback");
				return null;
			}
			if (process.exitValue() != 0) {
				LOGGER.debug("Windows Documents folder lookup returned exit code {}; using a fallback",
						process.exitValue());
				return null;
			}
			String output;
			try (var stream = process.getInputStream()) {
				output = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
			}
			var matcher = WINDOWS_DOCUMENTS_ENTRY.matcher(output);
			return matcher.find() ? resolveConfiguredPath(matcher.group(1), home, environment) : null;
		} catch (IOException exception) {
			LOGGER.debug("Unable to read the Windows Documents folder setting; using a fallback", exception);
			return null;
		} catch (InterruptedException exception) {
			Thread.currentThread().interrupt();
			LOGGER.debug("Interrupted while reading the Windows Documents folder setting", exception);
			return null;
		} finally {
			if (process != null) {
				process.destroyForcibly();
			}
		}
	}

	private Path resolveConfiguredPath(String value, Path home) {
		return resolveConfiguredPath(value, home, Map.of());
	}

	private Path resolveConfiguredPath(String value, Path home, Map<String, String> environment) {
		var configuredPath = expandEnvironmentVariables(unquote(value), environment)
				.replace("${HOME}", home.toString()).replace("$HOME", home.toString());
		if (configuredPath.equals("~")) {
			configuredPath = home.toString();
		} else if (configuredPath.startsWith("~/")) {
			configuredPath = home.resolve(configuredPath.substring(2)).toString();
		}
		var path = Path.of(configuredPath);
		return (path.isAbsolute() ? path : home.resolve(path)).normalize();
	}

	private String expandEnvironmentVariables(String value, Map<String, String> environment) {
		var expanded = new StringBuilder();
		for (var index = 0; index < value.length();) {
			if (value.charAt(index) == '%') {
				var end = value.indexOf('%', index + 1);
				if (end > index + 1) {
					var variableName = value.substring(index + 1, end);
					expanded.append(environment.getOrDefault(variableName, value.substring(index, end + 1)));
					index = end + 1;
					continue;
				}
			}
			expanded.append(value.charAt(index++));
		}
		return expanded.toString();
	}

	private String unquote(String value) {
		var trimmed = value.trim();
		if (trimmed.length() >= 2 && trimmed.startsWith("\"") && trimmed.endsWith("\"")) {
			return trimmed.substring(1, trimmed.length() - 1);
		}
		return trimmed;
	}
}
