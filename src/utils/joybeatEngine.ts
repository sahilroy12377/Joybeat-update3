export type ConnectionType = 'BLUETOOTH' | 'WIRED';
export type SignalBucket = 'Strong' | 'Good' | 'Fair' | 'Weak' | 'Unavailable';
export type DropReasonProxy = 'range_drop' | 'sudden_drop' | 'manual_disconnect' | 'interrupted_recovery' | 'output_switched' | 'audio_noisy' | 'bt_off' | 'service_paused' | 'unknown';
export type ThemeMode = 'day' | 'night' | 'dark';

export const STRONG_MIN_DBM = -60;
export const GOOD_MIN_DBM = -70;
export const FAIR_MIN_DBM = -80;
export const WEAK_MAX_DBM = -81;
export const TREND_DELTA_THRESHOLD_DBM = 3;
export const RETENTION_WINDOW_MS = 48 * 60 * 60 * 1000;
export const MICRO_DISCONNECT_MERGE_MS = 25 * 1000;

export const KEY_ZEB_THUNDER = 'zeb_thunder';
export const KEY_NORD_BUDS = 'nord_buds_3r';
export const KEY_MAKPOWER = 'makpower';
export const KEY_UNKNOWN = 'unknown';

export const WIRED_LABEL = 'Wired / N/A';
export const TREND_UNAVAILABLE = 'Signal unavailable';
export const NOT_CONNECTED_LABEL = 'Not connected';
export const RSSI_UNAVAILABLE_OEM = 'RSSI unavailable (OEM)';

export interface PreviewDevice {
  deviceKey: string;
  displayName: string;
  subtitle: string;
  macAddress: string;
  connectionType: ConnectionType;
  imageUrl: string | null;
  isVector: boolean;
  lastBatteryPct: number | null;
  lastHasMic: boolean;
}

export interface PreviewSession {
  id: number;
  deviceKey: string;
  deviceName: string;
  deviceMac: string;
  connectionType: ConnectionType;
  isKnown: boolean;
  startMs: number;
  endMs: number | null;
  durationMs: number;
  disconnectCount: number;
  avgVolumePct: number;
  maxVolumePct: number;
  batteryPct: number | null;
  hasMic: boolean;
  minRssiDbm: number | null;
  avgRssiDbm: number | null;
  maxRssiDbm: number | null;
  lastRssiDbm: number | null;
  rssiSum: number;
  rssiSamples: number;
  weakSignalEvents: number;
  proximityTrend: string;
  disconnectReasonProxy: DropReasonProxy;
  gameModeActive?: boolean;
}

export interface MatchOutcome {
  device: PreviewDevice;
  isUnknown: boolean;
  autoBoundMac: boolean;
  macMaskedByAndroid: boolean;
  matchedBy: 'name' | 'mac' | 'none';
  updatedDevices: PreviewDevice[];
}

export interface SolarArcData {
  sunriseHourFloat: number;
  sunsetHourFloat: number;
  currentHourFloat: number;
  progress: number;
  isDaylight: boolean;
  sunriseLabel: string;
  sunsetLabel: string;
  currentTimeLabel: string;
}

export function createInitialKnownDevices(): PreviewDevice[] {
  return [
    {
      deviceKey: KEY_ZEB_THUNDER,
      displayName: 'Zebronics Zeb-Thunder',
      subtitle: 'Over-ear Bluetooth headphones',
      macAddress: '',
      connectionType: 'BLUETOOTH',
      imageUrl: '/assets/cutouts/ic_device_zeb_thunder.png',
      isVector: false,
      lastBatteryPct: null,
      lastHasMic: false,
    },
    {
      deviceKey: KEY_NORD_BUDS,
      displayName: 'OnePlus Buds Pro 3',
      subtitle: 'Wireless TWS earbuds',
      macAddress: '',
      connectionType: 'BLUETOOTH',
      imageUrl: '/assets/cutouts/ic_device_nord_buds.png',
      isVector: false,
      lastBatteryPct: null,
      lastHasMic: false,
    },
    {
      deviceKey: KEY_MAKPOWER,
      displayName: 'Makpower',
      subtitle: 'Wired 3.5mm earphone',
      macAddress: '',
      connectionType: 'WIRED',
      imageUrl: null,
      isVector: true,
      lastBatteryPct: null,
      lastHasMic: false,
    },
  ];
}

export function isMaskedMacAddress(mac: string): boolean {
  const clean = mac.trim().toUpperCase();
  return clean === '' || clean === '02:00:00:00:00:00' || clean === '00:00:00:00:00:00';
}

export function formatBatteryLabel(batteryPct: number | null, isWired = false): string {
  if (isWired) return 'Wired';
  if (batteryPct !== null && batteryPct >= 0 && batteryPct <= 100) return `Battery ${batteryPct}%`;
  return 'Battery --%';
}

export function formatDuration(durationMs: number): string {
  const totalSec = Math.max(0, Math.floor(durationMs / 1000));
  const h = Math.floor(totalSec / 3600);
  const m = Math.floor((totalSec % 3600) / 60);
  const s = totalSec % 60;
  if (h > 0) return `${h}h ${String(m).padStart(2, '0')}m`;
  if (m > 0) return `${m}m ${String(s).padStart(2, '0')}s`;
  return `${s} sec`;
}

export function formatPlannerDuration(minutes: number): string {
  const safe = Math.max(0, Math.floor(minutes));
  if (safe >= 60) {
    const h = Math.floor(safe / 60);
    const m = safe % 60;
    return `${h}h ${String(m).padStart(2, '0')}m`;
  }
  return `${safe}m`;
}

export function dateGroupHeader(timestampMs: number, nowMs = Date.now()): string {
  const d = new Date(timestampMs);
  const now = new Date(nowMs);
  const startOfDay = (dt: Date) => new Date(dt.getFullYear(), dt.getMonth(), dt.getDate()).getTime();
  const diffDays = Math.round((startOfDay(now) - startOfDay(d)) / (24 * 60 * 60 * 1000));
  if (diffDays === 0) return 'Today';
  if (diffDays === 1) return 'Yesterday';
  return d.toLocaleDateString([], { month: 'short', day: 'numeric' });
}

export function formatTimestamp(ms: number): string {
  return new Date(ms).toLocaleString([], {
    month: 'short',
    day: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
  });
}

export function scoreFromRssi(rssiDbm: number): number {
  const clamped = Math.min(-40, Math.max(-100, rssiDbm));
  return Math.min(100, Math.max(0, Math.floor(((clamped + 100) * 100) / 60)));
}

export function bucketFromRssi(rssiDbm: number): SignalBucket {
  if (rssiDbm >= STRONG_MIN_DBM) return 'Strong';
  if (rssiDbm >= GOOD_MIN_DBM) return 'Good';
  if (rssiDbm >= FAIR_MIN_DBM) return 'Fair';
  return 'Weak';
}

export function computeProximityTrend(recentSamples: number[]): string {
  if (recentSamples.length === 0) return TREND_UNAVAILABLE;
  if (recentSamples.length === 1) return 'Steady';
  const latest = recentSamples[recentSamples.length - 1];
  const earlier = recentSamples.slice(0, -1);
  const earlierAvg = earlier.reduce((acc, v) => acc + v, 0) / earlier.length;
  const delta = latest - earlierAvg;
  if (delta >= TREND_DELTA_THRESHOLD_DBM) return 'Getting closer';
  if (delta <= -TREND_DELTA_THRESHOLD_DBM) return 'Moving away';
  return 'Steady';
}

export function classifyDisconnectReason(
  lastRssiDbm: number | null,
  weakSignalEvents: number,
  manualTrigger = false,
): DropReasonProxy {
  if (manualTrigger) return 'manual_disconnect';
  if (lastRssiDbm === null) return 'unknown';
  if (lastRssiDbm <= WEAK_MAX_DBM || (weakSignalEvents > 0 && lastRssiDbm <= -74)) {
    return 'range_drop';
  }
  return 'sudden_drop';
}

export function formatSignalLabel(rssiDbm: number | null, isWired = false, isConnected = true): string {
  if (isWired) return WIRED_LABEL;
  if (!isConnected) return NOT_CONNECTED_LABEL;
  if (rssiDbm === null) return RSSI_UNAVAILABLE_OEM;
  return `${bucketFromRssi(rssiDbm)} (${scoreFromRssi(rssiDbm)}%)`;
}

export function formatSignalDetailed(
  rssiDbm: number | null,
  trend?: string | null,
  isWired = false,
  isConnected = true,
): string {
  if (isWired) return WIRED_LABEL;
  if (!isConnected) return NOT_CONNECTED_LABEL;
  if (rssiDbm === null) return RSSI_UNAVAILABLE_OEM;
  const base = `${bucketFromRssi(rssiDbm)} · ${scoreFromRssi(rssiDbm)}% (${rssiDbm} dBm)`;
  if (trend && trend.trim().length > 0 && trend !== TREND_UNAVAILABLE) {
    return `${base} · ${trend}`;
  }
  return base;
}

export function formatDropReasonLabel(reason: DropReasonProxy | null): string {
  if (reason === 'range_drop') return 'Range drop';
  if (reason === 'sudden_drop') return 'Sudden drop';
  if (reason === 'manual_disconnect') return 'Manual disconnect';
  if (reason === 'output_switched') return 'Switched output';
  if (reason === 'audio_noisy') return 'Audio paused (noisy)';
  if (reason === 'bt_off') return 'Bluetooth off';
  if (reason === 'service_paused') return 'Monitor paused';
  if (reason === 'interrupted_recovery') return 'Ended on restart';
  return 'Manual disconnect';
}

function formatHourFloat(hourFloat: number): string {
  const totalMinutes = Math.min(23 * 60 + 59, Math.max(0, Math.floor(hourFloat * 60)));
  const h24 = Math.floor(totalMinutes / 60);
  const min = totalMinutes % 60;
  const amPm = h24 >= 12 ? 'PM' : 'AM';
  const h12 = h24 === 0 ? 12 : h24 > 12 ? h24 - 12 : h24;
  return `${h12}:${String(min).padStart(2, '0')} ${amPm}`;
}

export function computeSolarArc(nowMs = Date.now(), latDeg = 28.6139, lonDeg = 77.209): SolarArcData {
  const d = new Date(nowMs);
  const start = new Date(d.getFullYear(), 0, 0);
  const dayOfYear = Math.floor((nowMs - start.getTime()) / (1000 * 60 * 60 * 24));
  const tzOffsetHours = -d.getTimezoneOffset() / 60;
  const rad = Math.PI / 180;
  const declRad = (23.45 * Math.sin(((360 / 365) * (dayOfYear - 81)) * rad)) * rad;
  const latRad = Math.min(66, Math.max(-66, latDeg)) * rad;
  const cosHourAngle = Math.min(0.99, Math.max(-0.99, -Math.tan(latRad) * Math.tan(declRad)));
  const hourAngleDeg = Math.acos(cosHourAngle) / rad;
  const bRad = ((360 / 365) * (dayOfYear - 81)) * rad;
  const eotMinutes = 9.87 * Math.sin(2 * bRad) - 7.53 * Math.cos(bRad) - 1.5 * Math.sin(bRad);
  const solarNoon = 12 + tzOffsetHours - lonDeg / 15 - eotMinutes / 60;
  const halfDayHours = hourAngleDeg / 15;
  const sunriseH = Math.min(9, Math.max(4, solarNoon - halfDayHours));
  const sunsetH = Math.min(21.5, Math.max(15.5, solarNoon + halfDayHours));
  const currentH = d.getHours() + d.getMinutes() / 60;
  const isDaylight = currentH >= sunriseH && currentH <= sunsetH;
  const progress =
    currentH <= sunriseH ? 0 : currentH >= sunsetH ? 1 : (currentH - sunriseH) / Math.max(1, sunsetH - sunriseH);

  return {
    sunriseHourFloat: sunriseH,
    sunsetHourFloat: sunsetH,
    currentHourFloat: currentH,
    progress,
    isDaylight,
    sunriseLabel: formatHourFloat(sunriseH),
    sunsetLabel: formatHourFloat(sunsetH),
    currentTimeLabel: formatHourFloat(currentH),
  };
}

export function matchBluetoothDevice(
  knownDevices: PreviewDevice[],
  rawNameInput: string,
  rawMacInput: string,
  autoBindMac: boolean,
): MatchOutcome {
  const knownBt = knownDevices.filter((d) => d.connectionType === 'BLUETOOTH');
  const rawName = rawNameInput.trim();
  const normalizedName = rawName.toLowerCase();
  const macMasked = isMaskedMacAddress(rawMacInput);
  const normalizedMac = macMasked ? '' : rawMacInput.trim().toUpperCase();

  let matched: PreviewDevice | undefined;
  let matchedBy: 'name' | 'mac' | 'none' = 'none';

  // Step 1: Name / alias-first lookup
  if (normalizedName.length > 0) {
    if (
      normalizedName.includes('buds 3 pro') ||
      normalizedName.includes('buds pro 3') ||
      normalizedName.includes('nord buds 3r') ||
      normalizedName.includes('nord buds') ||
      normalizedName.includes('oneplus')
    ) {
      matched = knownBt.find((d) => d.deviceKey === KEY_NORD_BUDS);
    } else if (
      normalizedName.includes('zeb-thunder') ||
      normalizedName.includes('zeb thunder') ||
      normalizedName.includes('zebronics') ||
      normalizedName.includes('thunder')
    ) {
      matched = knownBt.find((d) => d.deviceKey === KEY_ZEB_THUNDER);
    } else {
      matched = knownBt.find((d) => normalizedName.includes(d.displayName.toLowerCase()));
    }
    if (matched) matchedBy = 'name';
  }

  // Step 2: Saved valid non-masked MAC/ID fallback (handles renamed devices)
  if (!matched && normalizedMac.length > 0) {
    matched = knownBt.find((d) => {
      const saved = d.macAddress.trim().toUpperCase();
      return saved.length > 0 && !isMaskedMacAddress(saved) && saved === normalizedMac;
    });
    if (matched) matchedBy = 'mac';
  }

  let updatedDevices = knownDevices;
  let autoBoundMac = false;

  if (matched && autoBindMac && normalizedMac.length > 0) {
    const existing = matched.macAddress.trim().toUpperCase();
    if (existing === '' || isMaskedMacAddress(existing)) {
      const targetKey = matched.deviceKey;
      updatedDevices = knownDevices.map((d) =>
        d.deviceKey === targetKey ? { ...d, macAddress: normalizedMac } : d,
      );
      matched = { ...matched, macAddress: normalizedMac };
      autoBoundMac = true;
    }
  }

  if (matched) {
    return {
      device: matched,
      isUnknown: false,
      autoBoundMac,
      macMaskedByAndroid: macMasked,
      matchedBy,
      updatedDevices,
    };
  }

  return {
    device: {
      deviceKey: KEY_UNKNOWN,
      displayName: rawName.length > 0 ? rawName : 'Unknown Bluetooth device',
      subtitle: 'Unrecognized audio accessory',
      macAddress: normalizedMac,
      connectionType: 'BLUETOOTH',
      imageUrl: null,
      isVector: true,
      lastBatteryPct: null,
      lastHasMic: false,
    },
    isUnknown: true,
    autoBoundMac: false,
    macMaskedByAndroid: macMasked,
    matchedBy: 'none',
    updatedDevices: knownDevices,
  };
}
