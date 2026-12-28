/**
 * What the Install dialog is being read on, as far as it changes which way of
 * getting the app comes first.
 *
 *   android  Google Play works here.
 *   private  F-Droid first: a recent Huawei has no Play Store, and someone on
 *            GrapheneOS or in a privacy browser would rather not use it.
 *   amazon   A Fire tablet: no Play Store, so the app file first.
 *   desktop  A computer: the app file is the one thing it can download.
 *   ios      There is no version to install.
 *   old      Android from before the oldest one the app runs on.
 */
export type Device = 'android' | 'private' | 'amazon' | 'desktop' | 'ios' | 'old';

/** Android 7, the app's minSdk 24. */
const MIN_ANDROID = 7;

export type Source = 'play' | 'fdroid' | 'github';

export const ORDER: Record<Exclude<Device, 'ios' | 'old'>, Source[]> = {
	android: ['play', 'fdroid', 'github'],
	private: ['fdroid', 'github', 'play'],
	amazon: ['github', 'fdroid', 'play'],
	desktop: ['github', 'fdroid', 'play'],
};

export type Signals = {
	ua: string;
	/** `navigator.platform` */
	platform?: string;
	touchPoints?: number;
	/** `navigator.userAgentData.brands`, names only */
	brands?: string[];
	/** The `model` and `platformVersion` client hints, which take an async call to read. */
	model?: string;
	platformVersion?: string;
};

/**
 * The Android version, or undefined when nothing says. Chrome since 110 writes
 * "Android 10" in every user agent and keeps the real one in the client hint,
 * so the hint wins. Firefox raises anything older to 10 as well and has no
 * hint: an old phone on it can't be told apart and is offered the downloads.
 */
export function androidVersion({ ua, platformVersion }: Signals): number | undefined {
	const inUa = ua.match(/Android (\d+)/)?.[1];
	if (!inUa) return undefined;
	return Number.parseInt(platformVersion ?? '', 10) || Number(inUa);
}

export function deviceOf(signals: Signals): Device {
	const { ua, platform = '', touchPoints = 0, brands = [], model } = signals;
	// First, because it goes for a Fire tablet or a Huawei as much as for any other.
	if ((androidVersion(signals) ?? MIN_ANDROID) < MIN_ANDROID) return 'old';
	// Before the iPad test: Silk's desktop view calls itself a Mac, on a touch screen.
	if (/\bSilk\//.test(ua) || /Android.*\bKF[A-Z]{2,}\b/.test(ua)) return 'amazon';
	// iPadOS reports itself as a Mac; a touch screen gives it away.
	if (/iPhone|iPad|iPod/.test(ua) || (/Macintosh/.test(ua) && touchPoints > 1)) return 'ios';
	if (/Huawei|HMSCore|HarmonyOS|OpenHarmony/i.test(ua)) return 'private';
	// Chrome asks for desktop sites on a large Android tablet and says X11, but the processor is still ARM.
	const android = /Android/i.test(ua) || (/X11; Linux/.test(ua) && touchPoints > 1 && /Linux (arm|aarch64)/.test(platform));
	if (!android) return 'desktop';
	// GrapheneOS can't be read directly. Its browser, Vanadium, passes for Chrome
	// but gives the phone's model as "K", where Chrome gives the real one.
	const vanadium = model === 'K';
	const privacyBrowser = brands.some((b) => /Brave|DuckDuckGo/.test(b)) || /DuckDuckGo\/|\b(Focus|Klar)\//.test(ua);
	return vanadium || privacyBrowser ? 'private' : 'android';
}

/**
 * Fire tablets by the kind of app they run, from the "abi" row of Amazon's
 * specifications (developer.amazon.com/docs/device-specs). The processor says
 * nothing: the 32-bit ones here have 64-bit chips. Silk names the model in the
 * user agent, except in its desktop view. Models older than these run Android
 * 5 or less, and get the notice for `old`.
 */
const FIRE_64 = /\bKF(TRWI|TRPWI|QUWI|RAWI|RAPWI|RASWI|TUWI|SNWI)\b/;
const FIRE_32 = /\bKF(MUWI|MAWI|KAWI|ONWI)\b/;

/** Which app file to start on. */
export function abiFor(device: Device, { ua, platform = '' }: Signals): 'arm64-v8a' | 'armeabi-v7a' | 'universal' {
	if (device === 'amazon') {
		if (FIRE_64.test(ua)) return 'arm64-v8a';
		// A model not listed yet, or not named: the file that always works.
		return FIRE_32.test(ua) ? 'armeabi-v7a' : 'universal';
	}
	// A 64-bit phone says armv8l or aarch64, even from a 32-bit browser.
	return device !== 'desktop' && /armv7/.test(platform) ? 'armeabi-v7a' : 'arm64-v8a';
}
