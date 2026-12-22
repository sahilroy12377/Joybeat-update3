import { useEffect, useMemo, useRef, useState } from 'react';
import {
  AlertTriangle,
  ArrowLeft,
  ArrowLeftRight,
  Bell,
  Bluetooth,
  CheckCircle2,
  ChevronRight,
  FileCode2,
  FileImage,
  Folder,
  Gamepad2,
  Layers,
  LayoutGrid,
  Moon,
  Pause,
  Play,
  RotateCcw,
  Rows3,
  Shield,
  SlidersHorizontal,
  Sun,
  SunMoon,
  Volume2,
} from 'lucide-react';
import { PROJECT_FILES, TRANSPARENT_PNG_ASSETS } from '../data/projectBundle';
import {
  bucketFromRssi,
  classifyDisconnectReason,
  computeProximityTrend,
  computeSolarArc,
  createInitialKnownDevices,
  dateGroupHeader,
  formatBatteryLabel,
  formatDropReasonLabel,
  formatDuration,
  formatPlannerDuration,
  formatSignalDetailed,
  formatSignalLabel,
  formatTimestamp,
  isMaskedMacAddress,
  KEY_MAKPOWER,
  KEY_NORD_BUDS,
  KEY_UNKNOWN,
  KEY_ZEB_THUNDER,
  matchBluetoothDevice,
  MICRO_DISCONNECT_MERGE_MS,
  NOT_CONNECTED_LABEL,
  RETENTION_WINDOW_MS,
  RSSI_UNAVAILABLE_OEM,
  TREND_UNAVAILABLE,
  WIRED_LABEL,
  type DropReasonProxy,
  type MatchOutcome,
  type PreviewDevice,
  type PreviewSession,
  type ThemeMode,
} from '../utils/joybeatEngine';

interface ZipPracticalPreviewProps {
  onSelectSourceFile: (path: string) => void;
}

type SectionTab = 'devices' | 'graphs' | 'logs' | 'diagnostics';
type InspectorTab = 'events' | 'matcher' | 'tree';

const SECTION_TABS: { id: SectionTab; label: string }[] = [
  { id: 'devices', label: 'Devices' },
  { id: 'graphs', label: 'Graphs' },
  { id: 'logs', label: 'Logs' },
  { id: 'diagnostics', label: 'Diagnostics' },
];

interface PopupState {
  id: number;
  device: PreviewDevice;
  isConnected: boolean;
  isUnknown: boolean;
  macMaskedByAndroid: boolean;
  batteryPct: number | null;
  volumePct: number;
  sessionDurationMs: number;
  lastRssiDbm: number | null;
  proximityTrend: string;
  disconnectReasonProxy: DropReasonProxy;
}

interface TreeEntry {
  path: string;
  name: string;
  folder: string;
  meta: string;
  selectablePath: string | null;
}

const AUTO_DISMISS_MS = 6000;
const MAX_TREND_SAMPLES = 4;

const THEME_TOKENS: Record<
  ThemeMode,
  {
    canvas: string;
    surface: string;
    surfaceAlt: string;
    border: string;
    text: string;
    textSec: string;
    muted: string;
    accent: string;
    accentSoft: string;
    warn: string;
    warnSoft: string;
    danger: string;
    dangerSoft: string;
    label: string;
  }
> = {
  day: {
    canvas: '#F3F6F8',
    surface: '#FFFFFF',
    surfaceAlt: '#EDF2F5',
    border: '#DDE5EC',
    text: '#0F172A',
    textSec: '#334155',
    muted: '#64748B',
    accent: '#0F766E',
    accentSoft: '#E5F4F2',
    warn: '#B45309',
    warnSoft: '#FEF3C7',
    danger: '#C2410C',
    dangerSoft: '#FFEDD5',
    label: 'Day',
  },
  night: {
    canvas: '#0F172A',
    surface: '#172136',
    surfaceAlt: '#1F2B44',
    border: '#2B3A57',
    text: '#F1F5F9',
    textSec: '#CBD5E1',
    muted: '#94A3B8',
    accent: '#2DD4BF',
    accentSoft: '#134E4A',
    warn: '#FBBF24',
    warnSoft: '#3B2A10',
    danger: '#FB923C',
    dangerSoft: '#431F12',
    label: 'Night',
  },
  dark: {
    canvas: '#05070A',
    surface: '#0E1218',
    surfaceAlt: '#161B24',
    border: '#232A36',
    text: '#F8FAFC',
    textSec: '#CBD5E1',
    muted: '#8B95A5',
    accent: '#2DD4BF',
    accentSoft: '#103130',
    warn: '#FBBF24',
    warnSoft: '#2F230D',
    danger: '#FB923C',
    dangerSoft: '#33180E',
    label: 'Dark',
  },
};

function MakpowerVector({ className = 'w-20 h-20' }: { className?: string }) {
  return (
    <svg viewBox="0 0 180 180" className={className} role="img" aria-label="Makpower">
      <circle cx="90" cy="90" r="64" fill="#E0F2FE" fillOpacity="0.45" />
      <path d="M56,74 C56,102 74,110 90,118" fill="none" stroke="#0F172A" strokeWidth="4.5" strokeLinecap="round" />
      <path d="M124,74 C124,102 106,110 90,118" fill="none" stroke="#0F172A" strokeWidth="4.5" strokeLinecap="round" />
      <path d="M90,118 L90,136" fill="none" stroke="#0F172A" strokeWidth="5" strokeLinecap="round" />
      <path d="M84,114 L96,114 L94,124 L86,124 Z" fill="#0284C7" />
      <path d="M111,88 L121,92 L117,104 L107,100 Z" fill="#0284C7" />
      <circle cx="114" cy="95.8" r="1.8" fill="#FFFFFF" />
      <path d="M43,54 C43,45 50,40 58,40 C65,40 70,46 70,54 L70,66 C70,73 64,77 56,77 C48,77 43,72 43,65 Z" fill="#0F172A" />
      <rect x="49" y="50" width="13" height="17" fill="#0284C7" />
      <path d="M137,54 C137,45 130,40 122,40 C115,40 110,46 110,54 L110,66 C110,73 116,77 124,77 C132,77 137,72 137,65 Z" fill="#0F172A" />
      <rect x="118" y="50" width="13" height="17" fill="#0284C7" />
      <rect x="85" y="134" width="10" height="12" fill="#334155" />
      <rect x="88" y="146" width="4" height="12" fill="#64748B" />
    </svg>
  );
}

function UnknownRadarSvg({ isDark }: { isDark: boolean }) {
  const ink = isDark ? '#FFFFFF' : '#000000';
  const coreBg = isDark ? '#1A1A1F' : '#F2F2F5';
  const sweepConic = isDark
    ? 'conic-gradient(from 0deg, transparent 0deg 260deg, rgba(255,255,255,0.22) 340deg, rgba(255,255,255,0.45) 360deg)'
    : 'conic-gradient(from 0deg, transparent 0deg 260deg, rgba(0,0,0,0.16) 340deg, rgba(0,0,0,0.34) 360deg)';
  return (
    <div className="relative w-28 h-28 flex items-center justify-center">
      <div
        className="absolute inset-0 rounded-full"
        style={{ border: `1px solid ${isDark ? 'rgba(255,255,255,0.10)' : 'rgba(0,0,0,0.10)'}` }}
      />
      <div
        className="absolute inset-4 rounded-full"
        style={{ border: `1px solid ${isDark ? 'rgba(255,255,255,0.14)' : 'rgba(0,0,0,0.14)'}` }}
      />
      <div className="anim-radar-sweep absolute inset-0 rounded-full" style={{ background: sweepConic }}>
        <div
          className="absolute left-1/2 top-1/2 w-1/2 h-[1.5px] -translate-y-1/2 origin-left"
          style={{ backgroundColor: ink, opacity: 0.72 }}
        />
      </div>
      <div className="anim-radar-ring-1 absolute inset-0 rounded-full" style={{ border: `1.5px solid ${ink}` }} />
      <div className="anim-radar-ring-2 absolute inset-0 rounded-full" style={{ border: `1.5px solid ${ink}` }} />
      <div className="anim-radar-ring-3 absolute inset-0 rounded-full" style={{ border: `1.5px solid ${ink}` }} />
      <div
        className="relative w-12 h-12 rounded-full flex items-center justify-center anim-radar-core"
        style={{ backgroundColor: coreBg, border: `1px solid ${isDark ? 'rgba(255,255,255,0.22)' : 'rgba(0,0,0,0.2)'}` }}
      >
        <AlertTriangle className="w-5 h-5" style={{ color: ink }} />
      </div>
    </div>
  );
}

function getDeviceAccent(deviceKey: string, isDark: boolean) {
  if (deviceKey === KEY_MAKPOWER) {
    return isDark
      ? { primary: '#38BDF8', glow: '#0EA5E9', softBg: '#0C2A3B', onPrimary: '#04141F' }
      : { primary: '#0284C7', glow: '#38BDF8', softBg: '#E0F2FE', onPrimary: '#FFFFFF' };
  }
  if (deviceKey === KEY_NORD_BUDS) {
    return isDark
      ? { primary: '#4ADE80', glow: '#22C55E', softBg: '#0B2D1A', onPrimary: '#051A0D' }
      : { primary: '#16A34A', glow: '#4ADE80', softBg: '#DCFCE7', onPrimary: '#FFFFFF' };
  }
  if (deviceKey === KEY_ZEB_THUNDER) {
    return isDark
      ? { primary: '#2DD4BF', glow: '#14B8A6', softBg: '#0C2E2B', onPrimary: '#041E1C' }
      : { primary: '#0D9488', glow: '#2DD4BF', softBg: '#CCFBF1', onPrimary: '#FFFFFF' };
  }
  return isDark
    ? { primary: '#FFFFFF', glow: '#E4E4E7', softBg: '#1A1A1F', onPrimary: '#000000' }
    : { primary: '#000000', glow: '#52525B', softBg: '#F2F2F5', onPrimary: '#FFFFFF' };
}

function DeviceArtwork({
  device,
  active,
  isDark = false,
  sizeClass = 'w-20 h-20',
}: {
  device: PreviewDevice;
  active: boolean;
  isDark?: boolean;
  sizeClass?: string;
}) {
  const animClass = active ? 'anim-float-3d' : 'anim-float-3d-idle';
  const glowAnim = active ? 'anim-under-glow' : 'anim-under-glow-idle';
  if (device.deviceKey === KEY_UNKNOWN) return <UnknownRadarSvg isDark={isDark} />;
  const accent = getDeviceAccent(device.deviceKey, isDark);
  return (
    <div className="relative isolate inline-flex items-center justify-center pb-2">
      <div
        aria-hidden="true"
        className={`pointer-events-none absolute bottom-0 left-1/2 -translate-x-1/2 w-[82%] h-[22%] rounded-full blur-[5px] ${glowAnim}`}
        style={{
          background: `radial-gradient(ellipse at center, ${accent.glow}CC 0%, ${accent.primary}66 48%, transparent 78%)`,
        }}
      />
      {device.isVector ? (
        <div className={`relative z-10 ${animClass}`}>
          <MakpowerVector className={sizeClass} />
        </div>
      ) : (
        <img
          src={device.imageUrl ?? ''}
          alt={device.displayName}
          referrerPolicy="no-referrer"
          className={`relative z-10 ${sizeClass} object-contain ${animClass}`}
        />
      )}
    </div>
  );
}

function AnimatedBatteryIndicator({
  batteryPct,
  isWired,
  isActive,
  gameMode = false,
  isDark = false,
}: {
  batteryPct: number | null;
  isWired: boolean;
  isActive: boolean;
  gameMode?: boolean;
  isDark?: boolean;
}) {
  const validPct = batteryPct !== null && batteryPct >= 0 && batteryPct <= 100 ? batteryPct : null;
  const fillPct = isWired ? 100 : validPct !== null ? Math.max(8, validPct) : 0;

  const strokeColor = gameMode
    ? 'rgba(0, 240, 255, 0.88)'
    : isDark
      ? '#9CA3AF'
      : '#52525B';

  const fillColor = gameMode
    ? isWired
      ? '#00F0FF'
      : validPct === null
        ? 'transparent'
        : validPct <= 15
          ? '#FF3B5C'
          : validPct <= 35
            ? '#8B5CF6'
            : '#22FF88'
    : isWired
      ? isDark
        ? '#38BDF8'
        : '#0284C7'
      : validPct === null
        ? 'transparent'
        : validPct <= 15
          ? '#EF4444'
          : validPct <= 35
            ? '#F59E0B'
            : isDark
              ? '#4ADE80'
              : '#16A34A';

  const label = formatBatteryLabel(validPct, isWired);

  return (
    <span className="inline-flex items-center gap-1.5 tabular-nums">
      <svg width="26" height="13" viewBox="0 0 26 13" aria-hidden="true" className="shrink-0">
        <rect
          x="0.8"
          y="0.8"
          width="21"
          height="11.4"
          rx="3"
          fill="none"
          stroke={strokeColor}
          strokeWidth="1.4"
        />
        <rect x="23" y="3.8" width="2.5" height="5.4" rx="1.1" fill={strokeColor} />
        {fillPct > 0 && fillColor !== 'transparent' ? (
          <rect
            x="3"
            y="3"
            width={Math.max(1.5, (16.6 * fillPct) / 100)}
            height="7"
            rx="1.6"
            fill={fillColor}
            className={isActive || gameMode ? 'anim-battery-pulse' : ''}
            style={{ transition: 'width 480ms cubic-bezier(0.2, 0, 0, 1), fill 300ms ease' }}
          />
        ) : (
          <line
            x1="6"
            y1="6.5"
            x2="16.5"
            y2="6.5"
            stroke={strokeColor}
            strokeOpacity="0.55"
            strokeWidth="1.4"
            strokeLinecap="round"
          />
        )}
      </svg>
      <span
        className={`text-[10px] leading-none whitespace-nowrap ${gameMode || isActive ? 'font-semibold' : 'font-medium'}`}
        style={{ color: gameMode ? '#E2F8FF' : isDark ? '#CBD5E1' : '#334155' }}
      >
        {label}
      </span>
    </span>
  );
}

function GameModeMicroBadge() {
  return (
    <span
      className="inline-flex items-center gap-1 px-1.5 py-0.5 rounded-[5px] text-[9px] font-bold tracking-wider shrink-0"
      style={{ backgroundColor: '#0D121F', color: '#22FF88', border: '1px solid rgba(0,240,255,0.45)' }}
    >
      <Gamepad2 className="w-2.5 h-2.5" style={{ color: '#00F0FF' }} />
      GAME
    </span>
  );
}

export function ZipPracticalPreview({ onSelectSourceFile }: ZipPracticalPreviewProps) {
  const [sectionTab, setSectionTab] = useState<SectionTab>('devices');
  const [inspectorTab, setInspectorTab] = useState<InspectorTab>('events');
  const [themeMode, setThemeMode] = useState<ThemeMode>('day');
  const [autoSlide, setAutoSlide] = useState(true);
  const [verticalDeck, setVerticalDeck] = useState(false);

  const [knownDevices, setKnownDevices] = useState<PreviewDevice[]>(createInitialKnownDevices);
  const [sessions, setSessions] = useState<PreviewSession[]>([]);
  const [connectedKeys, setConnectedKeys] = useState<string[]>([]);
  const [connectedStartMap, setConnectedStartMap] = useState<Record<string, number>>({});
  const [connectedTotalMap, setConnectedTotalMap] = useState<Record<string, number>>({});
  const [activeKey, setActiveKey] = useState<string | null>(null);
  const [activeBtKey, setActiveBtKey] = useState<string | null>(null);
  const [recentRssiSamples, setRecentRssiSamples] = useState<number[]>([]);
  const [serviceRunning, setServiceRunning] = useState(true);
  const [nowMs, setNowMs] = useState(() => Date.now());
  const [lifecycleNote, setLifecycleNote] = useState<string | null>(null);

  const [permOverlay, setPermOverlay] = useState(true);
  const [permBluetooth, setPermBluetooth] = useState(true);
  const [permNotif, setPermNotif] = useState(true);
  const [btEnabled, setBtEnabled] = useState(true);

  const [batteryAvailable, setBatteryAvailable] = useState(true);
  const [batteryValue, setBatteryValue] = useState(82);
  const [rssiAvailable, setRssiAvailable] = useState(true);
  const [rssiValue, setRssiValue] = useState(-62);
  const [volumePct, setVolumePct] = useState(48);
  const [wiredHasMic, setWiredHasMic] = useState(true);

  const [matcherName, setMatcherName] = useState('Buds Pro 3');
  const [matcherMac, setMatcherMac] = useState('02:00:00:00:00:00');
  const [autoBindEnabled, setAutoBindEnabled] = useState(true);
  const [lastMatch, setLastMatch] = useState<MatchOutcome | null>(null);

  const [expandedFolders, setExpandedFolders] = useState<Record<string, boolean>>({
    'app/src/main/java/com/joybeat/app': true,
    'app/src/main/java/com/joybeat/app/ui': true,
    'app/src/main/res/drawable': true,
  });

  const [popup, setPopup] = useState<PopupState | null>(null);
  const [fallbackToast, setFallbackToast] = useState<string | null>(null);
  const [snackbarMsg, setSnackbarMsg] = useState<string | null>(null);
  const [selectedDetailKey, setSelectedDetailKey] = useState<string | null>(null);
  const [activeUnknownDevice, setActiveUnknownDevice] = useState<PreviewDevice | null>(null);
  const [gameModeKeys, setGameModeKeys] = useState<Set<string>>(() => new Set());
  const [boostTriggerId, setBoostTriggerId] = useState(0);
  const [boostBurstActiveKey, setBoostBurstActiveKey] = useState<string | null>(null);
  const [boostBannerKey, setBoostBannerKey] = useState<string | null>(null);
  const [calloutText, setCalloutText] = useState<'GAME MODE LOCKED' | 'BOOST ENGAGED'>('GAME MODE LOCKED');
  const [collapsingKey, setCollapsingKey] = useState<string | null>(null);
  const [isPlaybackActive, setIsPlaybackActive] = useState(true);
  const [logsSubTab, setLogsSubTab] = useState<'activity' | 'game'>('activity');
  const dismissTimerRef = useRef<number | null>(null);
  const toastTimerRef = useRef<number | null>(null);
  const snackTimerRef = useRef<number | null>(null);
  const boostBurstTimerRef = useRef<number | null>(null);
  const boostBannerTimerRef = useRef<number | null>(null);
  const calloutSwapTimerRef = useRef<number | null>(null);
  const collapseTimerRef = useRef<number | null>(null);
  const lastInteractionRef = useRef<number>(0);
  const nextSessionIdRef = useRef(1);
  const nextPopupIdRef = useRef(1);

  const tk = THEME_TOKENS[themeMode];
  const hasOpenSession = sessions.some((s) => s.endMs === null) || connectedKeys.length > 0;

  useEffect(() => {
    const id = window.setInterval(() => setNowMs(Date.now()), hasOpenSession ? 1000 : 30000);
    return () => window.clearInterval(id);
  }, [hasOpenSession]);

  // Auto-Slide smoothly cycles sections and pauses on touch/click/popup/details.
  useEffect(() => {
    if (!autoSlide || popup !== null || selectedDetailKey !== null) return;
    const id = window.setInterval(() => {
      if (Date.now() - lastInteractionRef.current < 6500) return;
      setSectionTab((prev) => {
        const idx = SECTION_TABS.findIndex((t) => t.id === prev);
        return SECTION_TABS[(idx + 1) % SECTION_TABS.length].id;
      });
    }, 6500);
    return () => window.clearInterval(id);
  }, [autoSlide, popup, selectedDetailKey]);

  useEffect(() => {
    return () => {
      if (dismissTimerRef.current !== null) window.clearTimeout(dismissTimerRef.current);
      if (toastTimerRef.current !== null) window.clearTimeout(toastTimerRef.current);
      if (snackTimerRef.current !== null) window.clearTimeout(snackTimerRef.current);
      if (boostBurstTimerRef.current !== null) window.clearTimeout(boostBurstTimerRef.current);
      if (boostBannerTimerRef.current !== null) window.clearTimeout(boostBannerTimerRef.current);
      if (calloutSwapTimerRef.current !== null) window.clearTimeout(calloutSwapTimerRef.current);
      if (collapseTimerRef.current !== null) window.clearTimeout(collapseTimerRef.current);
    };
  }, []);

  const showSnackbar = (msg: string) => {
    setSnackbarMsg(msg);
    if (snackTimerRef.current !== null) window.clearTimeout(snackTimerRef.current);
    snackTimerRef.current = window.setTimeout(() => setSnackbarMsg(null), 3600);
  };

  const markInteraction = () => {
    lastInteractionRef.current = Date.now();
  };

  const dismissPopup = () => {
    if (dismissTimerRef.current !== null) {
      window.clearTimeout(dismissTimerRef.current);
      dismissTimerRef.current = null;
    }
    setPopup(null);
  };

  const presentPopup = (data: Omit<PopupState, 'id'>) => {
    markInteraction();
    if (!permOverlay) {
      // High-priority notification fallback when overlay permission is off
      const msg = data.isUnknown
        ? 'Notification alert: Srikn, this is not your device'
        : `${data.device.displayName} ${data.isConnected ? 'connected' : 'disconnected'} (overlay off → notification fallback)`;
      setFallbackToast(msg);
      if (toastTimerRef.current !== null) window.clearTimeout(toastTimerRef.current);
      toastTimerRef.current = window.setTimeout(() => setFallbackToast(null), 4500);
      return;
    }
    if (dismissTimerRef.current !== null) window.clearTimeout(dismissTimerRef.current);
    setPopup({ ...data, id: nextPopupIdRef.current++ });
    dismissTimerRef.current = window.setTimeout(() => {
      setPopup(null);
      dismissTimerRef.current = null;
    }, AUTO_DISMISS_MS);
  };

  const cycleTheme = () => {
    markInteraction();
    setThemeMode((prev) => (prev === 'day' ? 'night' : prev === 'night' ? 'dark' : 'day'));
  };

  const computeDeviceAgg = (list: PreviewSession[], key: string, ts: number) => {
    const cutoff24h = ts - 24 * 60 * 60 * 1000;
    let connects = 0;
    let drops = 0;
    let sessionCount = 0;
    let firstSessionMs = 0;
    let last24hMs = 0;
    let lastRssi: number | null = null;
    let lastTrend = TREND_UNAVAILABLE;

    for (const s of list) {
      if (s.deviceKey !== key) continue;
      const dur = s.endMs === null ? Math.max(0, ts - s.startMs) : s.durationMs;
      connects += 1;
      sessionCount += 1;
      firstSessionMs = dur;
      drops += s.disconnectCount;
      if (s.startMs >= cutoff24h || (s.endMs ?? ts) >= cutoff24h) last24hMs += dur;
      if (lastRssi === null && s.lastRssiDbm !== null) {
        lastRssi = s.lastRssiDbm;
        lastTrend = s.proximityTrend;
      }
    }
    return { connects, drops, sessionCount, firstSessionMs, last24hMs, lastRssi, lastTrend };
  };

  const dashboard = useMemo(() => {
    const cutoff24h = nowMs - 24 * 60 * 60 * 1000;
    const nowDate = new Date(nowMs);
    const todayStart = new Date(nowDate.getFullYear(), nowDate.getMonth(), nowDate.getDate()).getTime();
    const todayEnd = todayStart + 24 * 60 * 60 * 1000;
    const yesterdayStart = todayStart - 24 * 60 * 60 * 1000;

    const makeDeviceBuckets = (): Record<string, number[]> => ({
      [KEY_ZEB_THUNDER]: Array(24).fill(0),
      [KEY_NORD_BUDS]: Array(24).fill(0),
      [KEY_MAKPOWER]: Array(24).fill(0),
    });

    const hourly = Array(24).fill(0);
    const hourlyByDevice = makeDeviceBuckets();
    const hourlyToday = Array(24).fill(0);
    const hourlyTodayByDevice = makeDeviceBuckets();
    const hourlyYesterday = Array(24).fill(0);
    const hourlyYesterdayByDevice = makeDeviceBuckets();

    const addRangeToBuckets = (
      startMs: number,
      endMs: number,
      deviceKey: string,
      targetTotal: number[],
      targetByDevice: Record<string, number[]>,
    ) => {
      if (endMs <= startMs) return 0;
      let cursor = startMs;
      while (cursor < endMs) {
        const d = new Date(cursor);
        const hr = d.getHours();
        const nextHour = new Date(d.getFullYear(), d.getMonth(), d.getDate(), hr + 1, 0, 0, 0).getTime();
        const chunkEnd = Math.min(endMs, nextHour);
        const chunkMs = Math.max(0, chunkEnd - cursor);
        const mins = Math.max(chunkMs > 0 ? 1 : 0, Math.floor(chunkMs / 60000));
        targetTotal[hr] = Math.min(60, targetTotal[hr] + mins);
        if (targetByDevice[deviceKey]) {
          targetByDevice[deviceKey][hr] = Math.min(60, targetByDevice[deviceKey][hr] + mins);
        }
        cursor = chunkEnd;
      }
      return endMs - startMs;
    };

    let total24h = 0;
    let todayMs = 0;
    let yesterdayMs = 0;
    let totalConnects = 0;
    let totalDrops = 0;
    const perKnown = new Map<string, number>();

    for (const s of sessions) {
      if (!s.isKnown || s.deviceKey === KEY_UNKNOWN) continue;
      const dur = s.endMs === null ? Math.max(0, nowMs - s.startMs) : s.durationMs;
      totalConnects += 1;
      totalDrops += s.disconnectCount;
      perKnown.set(s.deviceKey, (perKnown.get(s.deviceKey) ?? 0) + dur);
      const effectiveEnd = s.endMs ?? s.startMs + dur;

      if (effectiveEnd > cutoff24h) {
        total24h += addRangeToBuckets(
          Math.max(s.startMs, cutoff24h),
          Math.min(effectiveEnd, nowMs),
          s.deviceKey,
          hourly,
          hourlyByDevice,
        );
      }
      if (effectiveEnd > todayStart && s.startMs < todayEnd) {
        todayMs += addRangeToBuckets(
          Math.max(s.startMs, todayStart),
          Math.min(effectiveEnd, Math.min(todayEnd, nowMs)),
          s.deviceKey,
          hourlyToday,
          hourlyTodayByDevice,
        );
      }
      if (effectiveEnd > yesterdayStart && s.startMs < todayStart) {
        yesterdayMs += addRangeToBuckets(
          Math.max(s.startMs, yesterdayStart),
          Math.min(effectiveEnd, todayStart),
          s.deviceKey,
          hourlyYesterday,
          hourlyYesterdayByDevice,
        );
      }
    }

    let mostUsedKey: string | null = null;
    let mostUsedMs = 0;
    for (const [k, ms] of perKnown.entries()) {
      if (ms > mostUsedMs) {
        mostUsedMs = ms;
        mostUsedKey = k;
      }
    }

    return {
      hourly,
      hourlyByDevice,
      hourlyToday,
      hourlyTodayByDevice,
      todayMs,
      hourlyYesterday,
      hourlyYesterdayByDevice,
      yesterdayMs,
      total24h,
      totalConnects,
      totalDrops,
      mostUsedKey,
    };
  }, [sessions, nowMs]);

  const solarArc = useMemo(() => computeSolarArc(nowMs), [nowMs]);

  const deckDevices = useMemo(() => {
    if (activeKey === KEY_UNKNOWN && activeUnknownDevice) {
      return [activeUnknownDevice, ...knownDevices];
    }
    return knownDevices;
  }, [knownDevices, activeKey, activeUnknownDevice]);

  const featuredDevice = useMemo(() => {
    if (activeKey === KEY_UNKNOWN && activeUnknownDevice) return activeUnknownDevice;
    return (
      knownDevices.find((d) => d.deviceKey === activeKey) ??
      knownDevices.find((d) => d.deviceKey === dashboard.mostUsedKey) ??
      knownDevices[0]
    );
  }, [knownDevices, activeKey, activeUnknownDevice, dashboard.mostUsedKey]);

  const selectedDetailDevice = useMemo(() => {
    if (!selectedDetailKey) return null;
    if (selectedDetailKey === KEY_UNKNOWN && activeUnknownDevice) return activeUnknownDevice;
    return knownDevices.find((d) => d.deviceKey === selectedDetailKey) ?? null;
  }, [selectedDetailKey, knownDevices, activeUnknownDevice]);

  const currentRssi = rssiAvailable ? rssiValue : null;
  const currentBattery = batteryAvailable ? batteryValue : null;

  const simulateConnect = (targetKey: string, overrideName?: string, overrideMac?: string) => {
    const ts = Date.now();
    setNowMs(ts);
    setServiceRunning(true);
    setLifecycleNote(null);

    let device: PreviewDevice;
    let isUnknown = false;
    let macMasked = false;
    let workingDevices = knownDevices;

    if (targetKey === KEY_MAKPOWER) {
      const found = knownDevices.find((d) => d.deviceKey === KEY_MAKPOWER)!;
      device = { ...found, lastHasMic: wiredHasMic, lastBatteryPct: null };
      workingDevices = knownDevices.map((d) => (d.deviceKey === KEY_MAKPOWER ? device : d));
    } else if (targetKey === KEY_UNKNOWN) {
      const res = matchBluetoothDevice(
        knownDevices,
        overrideName ?? 'JBL Tune 510BT',
        overrideMac ?? 'A4:77:33:90:1B:4E',
        autoBindEnabled,
      );
      device = res.device;
      isUnknown = res.isUnknown;
      macMasked = res.macMaskedByAndroid;
      workingDevices = res.updatedDevices;
    } else {
      const found = knownDevices.find((d) => d.deviceKey === targetKey)!;
      const sampleMac = targetKey === KEY_NORD_BUDS ? '02:00:00:00:00:00' : '41:42:9A:00:11:22';
      macMasked = isMaskedMacAddress(sampleMac);
      device = { ...found, lastBatteryPct: currentBattery };
      workingDevices = knownDevices.map((d) => (d.deviceKey === targetKey ? device : d));
    }

    setKnownDevices(workingDevices);
    if (isUnknown) setActiveUnknownDevice(device);

    const isBt = device.connectionType === 'BLUETOOTH';
    const rssiVal = isBt ? currentRssi : null;
    const initSamples = rssiVal !== null ? [rssiVal] : [];
    const initTrend = isBt ? computeProximityTrend(initSamples) : WIRED_LABEL;
    const isGameTagged = gameModeKeys.has(device.deviceKey);
    if (isBt) {
      setActiveBtKey(device.deviceKey);
      setRecentRssiSamples(initSamples);
    }

    // Dual-Timer: keep ALL previously connected devices in connectedKeys with their Connected Timers running.
    setConnectedKeys((prev) => (prev.includes(device.deviceKey) ? prev : [device.deviceKey, ...prev]));
    setConnectedStartMap((prev) =>
      prev[device.deviceKey] !== undefined ? prev : { ...prev, [device.deviceKey]: ts },
    );

    // Pause/checkpoint any OTHER device holding the Active Timer without dropping its Connected Timer.
    const pausedOthers = sessions.map((s) => {
      if (s.deviceKey !== device.deviceKey && s.endMs === null) {
        return {
          ...s,
          endMs: ts,
          durationMs: Math.max(0, ts - s.startMs),
          disconnectCount: 0,
          disconnectReasonProxy: 'output_switched' as DropReasonProxy,
        };
      }
      return s;
    });

    // Merge brief micro-disconnect glitches (reconnected within 25s of last close).
    const mergeIdx = pausedOthers.findIndex(
      (s) =>
        s.deviceKey === device.deviceKey &&
        s.endMs !== null &&
        ts - s.endMs <= MICRO_DISCONNECT_MERGE_MS,
    );
    if (mergeIdx >= 0) {
      const mergedList = pausedOthers.map((s, idx) =>
        idx === mergeIdx
          ? {
              ...s,
              endMs: null,
              batteryPct: isBt ? currentBattery : null,
              gameModeActive: s.gameModeActive || isGameTagged,
              disconnectReasonProxy: 'unknown' as DropReasonProxy,
            }
          : s,
      );
      setSessions(mergedList);
      setActiveKey(device.deviceKey);
      setLifecycleNote(`Merged micro-glitch for ${device.displayName} into continuous session.`);
      return;
    }

    const closedPrev = pausedOthers.map((s) =>
      s.deviceKey === device.deviceKey && s.endMs === null
        ? {
            ...s,
            endMs: ts,
            durationMs: Math.max(0, ts - s.startMs),
            disconnectCount: 0,
            disconnectReasonProxy: 'output_switched' as DropReasonProxy,
          }
        : s,
    );

    const newSession: PreviewSession = {
      id: nextSessionIdRef.current++,
      deviceKey: device.deviceKey,
      deviceName: device.displayName,
      deviceMac: device.macAddress,
      connectionType: device.connectionType,
      isKnown: !isUnknown,
      startMs: ts,
      endMs: null,
      durationMs: 0,
      disconnectCount: 0,
      avgVolumePct: volumePct,
      maxVolumePct: volumePct,
      batteryPct: isBt ? currentBattery : null,
      hasMic: !isBt ? wiredHasMic : false,
      minRssiDbm: rssiVal,
      avgRssiDbm: rssiVal,
      maxRssiDbm: rssiVal,
      lastRssiDbm: rssiVal,
      rssiSum: rssiVal ?? 0,
      rssiSamples: rssiVal !== null ? 1 : 0,
      weakSignalEvents: rssiVal !== null && rssiVal <= -81 ? 1 : 0,
      proximityTrend: initTrend,
      disconnectReasonProxy: 'unknown',
      gameModeActive: isGameTagged,
    };

    setSessions([newSession, ...closedPrev]);
    setActiveKey(device.deviceKey);

    presentPopup({
      device,
      isConnected: true,
      isUnknown,
      macMaskedByAndroid: macMasked,
      batteryPct: isBt ? currentBattery : null,
      volumePct,
      sessionDurationMs: 0,
      lastRssiDbm: rssiVal,
      proximityTrend: initTrend,
      disconnectReasonProxy: 'unknown',
    });
  };

  // One-tap switch from the bottom Output Switcher bar (keeps Connected Timers running for ALL connected devices).
  const switchActiveOutput = (targetKey: string) => {
    markInteraction();
    if (targetKey === activeKey) {
      const curr =
        knownDevices.find((d) => d.deviceKey === targetKey) ??
        (targetKey === KEY_UNKNOWN ? activeUnknownDevice : null);
      if (curr) showSnackbar(`${curr.displayName} is already the Active Output.`);
      return;
    }
    if (!connectedKeys.includes(targetKey)) {
      simulateConnect(targetKey);
      return;
    }
    const ts = Date.now();
    setNowMs(ts);
    const device =
      knownDevices.find((d) => d.deviceKey === targetKey) ??
      (targetKey === KEY_UNKNOWN ? activeUnknownDevice : null);
    if (!device) return;
    const isBt = device.connectionType === 'BLUETOOTH';
    if (isBt) setActiveBtKey(device.deviceKey);

    // Pause/checkpoint previous Active Timer; keep ALL Connected Timers ticking uninterrupted.
    const paused = sessions.map((s) => {
      if (s.deviceKey !== targetKey && s.endMs === null) {
        return {
          ...s,
          endMs: ts,
          durationMs: Math.max(0, ts - s.startMs),
          disconnectCount: 0,
          disconnectReasonProxy: 'output_switched' as DropReasonProxy,
        };
      }
      return s;
    });

    const mergeIdx = paused.findIndex(
      (s) =>
        s.deviceKey === targetKey &&
        s.endMs !== null &&
        ts - s.endMs <= MICRO_DISCONNECT_MERGE_MS,
    );
    if (mergeIdx >= 0) {
      setSessions(
        paused.map((s, idx) =>
          idx === mergeIdx
            ? { ...s, endMs: null, disconnectReasonProxy: 'unknown' as DropReasonProxy }
            : s,
        ),
      );
    } else {
      const rssiVal = isBt ? currentRssi : null;
      const newSession: PreviewSession = {
        id: nextSessionIdRef.current++,
        deviceKey: device.deviceKey,
        deviceName: device.displayName,
        deviceMac: device.macAddress,
        connectionType: device.connectionType,
        isKnown: targetKey !== KEY_UNKNOWN,
        startMs: ts,
        endMs: null,
        durationMs: 0,
        disconnectCount: 0,
        avgVolumePct: volumePct,
        maxVolumePct: volumePct,
        batteryPct: isBt ? device.lastBatteryPct : null,
        hasMic: !isBt ? wiredHasMic : false,
        minRssiDbm: rssiVal,
        avgRssiDbm: rssiVal,
        maxRssiDbm: rssiVal,
        lastRssiDbm: rssiVal,
        rssiSum: rssiVal ?? 0,
        rssiSamples: rssiVal !== null ? 1 : 0,
        weakSignalEvents: 0,
        proximityTrend: isBt ? (rssiVal !== null ? 'Steady' : TREND_UNAVAILABLE) : WIRED_LABEL,
        disconnectReasonProxy: 'unknown',
        gameModeActive: gameModeKeys.has(device.deviceKey),
      };
      setSessions([newSession, ...paused]);
    }
    setActiveKey(targetKey);
    showSnackbar(`Active output → ${device.connectionType === 'WIRED' ? 'Wired' : device.displayName}`);
  };

  const cycleOutputSwitcher = () => {
    const orderedPool = connectedKeys.length > 1
      ? connectedKeys
      : [KEY_NORD_BUDS, KEY_ZEB_THUNDER, KEY_MAKPOWER];
    const currentIdx = activeKey ? orderedPool.indexOf(activeKey) : -1;
    const nextKey = orderedPool[(currentIdx + 1) % orderedPool.length];
    switchActiveOutput(nextKey);
  };

  const simulateDisconnect = (targetKey: string, manualTrigger = false) => {
    const ts = Date.now();
    setNowMs(ts);
    const open = sessions.find((s) => s.deviceKey === targetKey && s.endMs === null);
    const known = knownDevices.find((d) => d.deviceKey === targetKey);
    const isUnknown = targetKey === KEY_UNKNOWN;
    const device: PreviewDevice =
      known ?? {
        deviceKey: KEY_UNKNOWN,
        displayName: open?.deviceName ?? 'Unknown Bluetooth device',
        subtitle: 'Unrecognized audio accessory',
        macAddress: open?.deviceMac ?? '',
        connectionType: 'BLUETOOTH',
        imageUrl: null,
        isVector: true,
        lastBatteryPct: null,
        lastHasMic: false,
      };
    const isBt = device.connectionType === 'BLUETOOTH';
    const finalRssi = isBt ? currentRssi : null;
    const finalTrend = isBt ? computeProximityTrend(recentRssiSamples) : WIRED_LABEL;
    let durationMs = 0;
    let reason: DropReasonProxy = manualTrigger || !isBt ? 'manual_disconnect' : 'sudden_drop';

    const cutoffMs = ts - RETENTION_WINDOW_MS;
    const nextSessions = sessions
      .map((s) => {
        if (s.deviceKey === targetKey && s.endMs === null) {
          durationMs = isPlaybackActive ? s.durationMs + Math.max(0, ts - s.startMs) : s.durationMs;
          const weakEvents = s.weakSignalEvents + (finalRssi !== null && finalRssi <= -81 ? 1 : 0);
          reason = isBt ? classifyDisconnectReason(finalRssi ?? s.lastRssiDbm, weakEvents, manualTrigger) : 'manual_disconnect';
          return {
            ...s,
            endMs: ts,
            durationMs,
            disconnectCount: 1,
            lastRssiDbm: finalRssi ?? s.lastRssiDbm,
            weakSignalEvents: weakEvents,
            proximityTrend: finalTrend,
            disconnectReasonProxy: reason,
          };
        }
        return s;
      })
      .filter((s) => s.endMs === null || s.endMs >= cutoffMs);

    // Dual-Timer: disconnecting a device closes BOTH its Connected Timer and Active Timer.
    const startedAt = connectedStartMap[targetKey];
    if (startedAt !== undefined) {
      const elapsedConn = Math.max(0, ts - startedAt);
      setConnectedTotalMap((prev) => ({
        ...prev,
        [targetKey]: (prev[targetKey] ?? 0) + elapsedConn,
      }));
      setConnectedStartMap((prev) => {
        const next = { ...prev };
        delete next[targetKey];
        return next;
      });
    }
    const remainingConnected = connectedKeys.filter((k) => k !== targetKey);
    setConnectedKeys(remainingConnected);

    setSessions(nextSessions);
    if (activeBtKey === targetKey) {
      setActiveBtKey(null);
      setRecentRssiSamples([]);
    }
    if (activeKey === targetKey) {
      // Promote next remaining connected device cleanly without resetting its Connected Timer.
      const fallbackKey = remainingConnected[0] ?? null;
      if (fallbackKey) {
        const fbDev =
          knownDevices.find((d) => d.deviceKey === fallbackKey) ??
          (fallbackKey === KEY_UNKNOWN ? activeUnknownDevice : null);
        if (fbDev) {
          const isFbBt = fbDev.connectionType === 'BLUETOOTH';
          if (isFbBt) setActiveBtKey(fallbackKey);
          const resumedSession: PreviewSession = {
            id: nextSessionIdRef.current++,
            deviceKey: fbDev.deviceKey,
            deviceName: fbDev.displayName,
            deviceMac: fbDev.macAddress,
            connectionType: fbDev.connectionType,
            isKnown: fallbackKey !== KEY_UNKNOWN,
            startMs: ts,
            endMs: null,
            durationMs: 0,
            disconnectCount: 0,
            avgVolumePct: volumePct,
            maxVolumePct: volumePct,
            batteryPct: isFbBt ? fbDev.lastBatteryPct : null,
            hasMic: !isFbBt ? wiredHasMic : false,
            minRssiDbm: isFbBt ? currentRssi : null,
            avgRssiDbm: isFbBt ? currentRssi : null,
            maxRssiDbm: isFbBt ? currentRssi : null,
            lastRssiDbm: isFbBt ? currentRssi : null,
            rssiSum: isFbBt && currentRssi !== null ? currentRssi : 0,
            rssiSamples: isFbBt && currentRssi !== null ? 1 : 0,
            weakSignalEvents: 0,
            proximityTrend: isFbBt ? 'Steady' : WIRED_LABEL,
            disconnectReasonProxy: 'unknown',
            gameModeActive: gameModeKeys.has(fallbackKey),
          };
          setSessions([resumedSession, ...nextSessions]);
          setActiveKey(fallbackKey);
        } else {
          setActiveKey(null);
        }
      } else {
        setActiveKey(null);
      }
    }

    presentPopup({
      device,
      isConnected: false,
      isUnknown,
      macMaskedByAndroid: false,
      batteryPct: isBt ? device.lastBatteryPct : null,
      volumePct,
      sessionDurationMs: durationMs,
      lastRssiDbm: finalRssi,
      proximityTrend: finalTrend,
      disconnectReasonProxy: reason,
    });
  };

  const simulateRssiSample = () => {
    if (!activeBtKey || !rssiAvailable) {
      setLifecycleNote('Connect a Bluetooth device with RSSI enabled to record a sample.');
      return;
    }
    const next = [...recentRssiSamples, rssiValue].slice(-MAX_TREND_SAMPLES);
    const trend = computeProximityTrend(next);
    setRecentRssiSamples(next);
    setSessions((prev) =>
      prev.map((s) =>
        s.deviceKey === activeBtKey && s.endMs === null
          ? {
              ...s,
              lastRssiDbm: rssiValue,
              minRssiDbm: s.minRssiDbm !== null ? Math.min(s.minRssiDbm, rssiValue) : rssiValue,
              maxRssiDbm: s.maxRssiDbm !== null ? Math.max(s.maxRssiDbm, rssiValue) : rssiValue,
              avgRssiDbm: Math.round((s.rssiSum + rssiValue) / (s.rssiSamples + 1)),
              rssiSum: s.rssiSum + rssiValue,
              rssiSamples: s.rssiSamples + 1,
              weakSignalEvents: s.weakSignalEvents + (rssiValue <= -81 ? 1 : 0),
              proximityTrend: trend,
            }
          : s,
      ),
    );
    setLifecycleNote(`Recorded ${rssiValue} dBm · ${bucketFromRssi(rssiValue)} · ${trend}`);
  };

  const simulateOrphanRecovery = () => {
    const ts = Date.now();
    let closed = 0;
    let totalRecoveredMs = 0;
    setSessions((prev) =>
      prev.map((s) => {
        if (s.endMs === null) {
          closed += 1;
          const recovered = Math.max(s.durationMs, Math.max(0, ts - s.startMs));
          totalRecoveredMs += recovered;
          return {
            ...s,
            endMs: s.startMs + recovered,
            durationMs: recovered,
            disconnectCount: recovered > 0 ? 1 : 0,
            disconnectReasonProxy: 'interrupted_recovery',
          };
        }
        return s;
      }),
    );
    setActiveKey(null);
    setActiveBtKey(null);
    setRecentRssiSamples([]);
    setLifecycleNote(
      closed > 0
        ? `Recovered ${closed} session(s) cleanly from monotonic checkpoints (${formatDuration(totalRecoveredMs)} preserved — zero reset).`
        : 'No open sessions found — connect a device first.',
    );
  };

  const simulateLongSessionBoost = () => {
    const boostMs = (2 * 60 + 15) * 60 * 1000; // 2h 15m continuous jump
    const ts = Date.now();
    setNowMs(ts);
    if (!activeKey) {
      // Auto-start Zeb-Thunder backdated 2h 15m to demonstrate unlimited continuous duration.
      const dev = knownDevices.find((d) => d.deviceKey === KEY_ZEB_THUNDER)!;
      const startMs = ts - boostMs;
      const isGame = gameModeKeys.has(dev.deviceKey);
      const updated = knownDevices.map((d) =>
        d.deviceKey === dev.deviceKey ? { ...d, lastBatteryPct: currentBattery } : d,
      );
      setKnownDevices(updated);
      setConnectedKeys((prev) => (prev.includes(dev.deviceKey) ? prev : [dev.deviceKey, ...prev]));
      setConnectedStartMap((prev) => ({ ...prev, [dev.deviceKey]: startMs }));
      setActiveKey(dev.deviceKey);
      setActiveBtKey(dev.deviceKey);
      setSessions((prev) => [
        {
          id: nextSessionIdRef.current++,
          deviceKey: dev.deviceKey,
          deviceName: dev.displayName,
          deviceMac: dev.macAddress,
          connectionType: 'BLUETOOTH',
          isKnown: true,
          startMs,
          endMs: null,
          durationMs: boostMs,
          disconnectCount: 0,
          avgVolumePct: volumePct,
          maxVolumePct: volumePct,
          batteryPct: currentBattery,
          hasMic: false,
          minRssiDbm: currentRssi,
          avgRssiDbm: currentRssi,
          maxRssiDbm: currentRssi,
          lastRssiDbm: currentRssi,
          rssiSum: currentRssi ?? 0,
          rssiSamples: currentRssi !== null ? 1 : 0,
          weakSignalEvents: 0,
          proximityTrend: currentRssi !== null ? 'Steady' : TREND_UNAVAILABLE,
          disconnectReasonProxy: 'unknown',
          gameModeActive: isGame,
        },
        ...prev,
      ]);
      setLifecycleNote('Started 2h 15m continuous session — check Graphs & Devices (no cap or reset).');
      return;
    }

    setSessions((prev) =>
      prev.map((s) =>
        s.deviceKey === activeKey && s.endMs === null
          ? { ...s, startMs: s.startMs - boostMs, durationMs: s.durationMs + boostMs }
          : s,
      ),
    );
    setLifecycleNote('Extended active session by +2h 15m (distributed across 24h chart buckets).');
  };

  const handleToggleBluetooth = () => {
    const next = !btEnabled;
    setBtEnabled(next);
    if (!next) {
      const ts = Date.now();
      setNowMs(ts);
      const btConnected = connectedKeys.filter((k) => k !== KEY_MAKPOWER);
      if (btConnected.length > 0) {
        setConnectedTotalMap((prev) => {
          const updated = { ...prev };
          for (const k of btConnected) {
            const st = connectedStartMap[k];
            if (st !== undefined) updated[k] = (updated[k] ?? 0) + Math.max(0, ts - st);
          }
          return updated;
        });
        setConnectedStartMap((prev) => {
          const updated = { ...prev };
          for (const k of btConnected) delete updated[k];
          return updated;
        });
        setConnectedKeys((prev) => prev.filter((k) => k === KEY_MAKPOWER));
      }
      setSessions((prev) =>
        prev.map((s) =>
          s.endMs === null && s.connectionType === 'BLUETOOTH'
            ? {
                ...s,
                endMs: ts,
                durationMs: isPlaybackActive ? s.durationMs + Math.max(0, ts - s.startMs) : s.durationMs,
                disconnectCount: 1,
                disconnectReasonProxy: 'bt_off',
              }
            : s,
        ),
      );
      if (activeKey && activeKey !== KEY_MAKPOWER) {
        const closedDev =
          knownDevices.find((d) => d.deviceKey === activeKey) ??
          (activeKey === KEY_UNKNOWN ? activeUnknownDevice : null);
        setActiveKey(connectedKeys.includes(KEY_MAKPOWER) ? KEY_MAKPOWER : null);
        if (closedDev) {
          presentPopup({
            device: closedDev,
            isConnected: false,
            isUnknown: closedDev.deviceKey === KEY_UNKNOWN,
            macMaskedByAndroid: false,
            batteryPct: closedDev.lastBatteryPct,
            volumePct,
            sessionDurationMs: 0,
            lastRssiDbm: null,
            proximityTrend: NOT_CONNECTED_LABEL,
            disconnectReasonProxy: 'bt_off',
          });
        }
      }
      setActiveBtKey(null);
      setRecentRssiSamples([]);
      setLifecycleNote('Bluetooth OFF — closed all open BT sessions (including unknown devices).');
    }
  };

  const handleTogglePlayback = () => {
    const ts = Date.now();
    setNowMs(ts);
    setIsPlaybackActive((prev) => {
      const next = !prev;
      setSessions((curr) =>
        curr.map((s) => {
          if (s.endMs !== null || s.deviceKey !== activeKey) return s;
          if (!next) {
            // Pausing playback: checkpoint elapsed Active duration immediately.
            return {
              ...s,
              durationMs: Math.max(s.durationMs, s.durationMs + Math.max(0, ts - s.startMs)),
              startMs: ts,
            };
          }
          // Resuming playback: restart segment anchor without counting the silent gap.
          return { ...s, startMs: ts };
        }),
      );
      setLifecycleNote(
        next
          ? 'Audio playback resumed — Active Timer ticking again.'
          : 'Audio paused — Active Timer frozen (Connected Timer still running).',
      );
      return next;
    });
  };

  const toggleGameMode = (dev: PreviewDevice, enabled: boolean) => {
    markInteraction();
    // Subtle haptic feedback where supported (no-op safely on desktop browsers)
    try {
      navigator.vibrate?.(enabled ? 18 : 8);
    } catch {
      // Ignore unsupported vibrate errors
    }

    setGameModeKeys((prev) => {
      const next = new Set(prev);
      if (enabled) next.add(dev.deviceKey);
      else next.delete(dev.deviceKey);
      return next;
    });

    if (enabled) {
      setCollapsingKey((curr) => (curr === dev.deviceKey ? null : curr));
      setSessions((prev) =>
        prev.map((s) =>
          s.deviceKey === dev.deviceKey && s.endMs === null
            ? { ...s, gameModeActive: true }
            : s,
        ),
      );
      // Increment boostTriggerId so EVERY click replays the full ~750ms boot sequence cleanly.
      setBoostTriggerId((id) => id + 1);
      setBoostBurstActiveKey(dev.deviceKey);
      setBoostBannerKey(dev.deviceKey);
      setCalloutText('GAME MODE LOCKED');

      if (boostBurstTimerRef.current !== null) window.clearTimeout(boostBurstTimerRef.current);
      if (boostBannerTimerRef.current !== null) window.clearTimeout(boostBannerTimerRef.current);
      if (calloutSwapTimerRef.current !== null) window.clearTimeout(calloutSwapTimerRef.current);
      if (collapseTimerRef.current !== null) window.clearTimeout(collapseTimerRef.current);

      boostBurstTimerRef.current = window.setTimeout(() => {
        setBoostBurstActiveKey((curr) => (curr === dev.deviceKey ? null : curr));
      }, 760);
      calloutSwapTimerRef.current = window.setTimeout(() => {
        setCalloutText('BOOST ENGAGED');
      }, 360);
      boostBannerTimerRef.current = window.setTimeout(() => {
        setBoostBannerKey((curr) => (curr === dev.deviceKey ? null : curr));
      }, 920);
      showSnackbar('GAME MODE LOCKED · Power-up sequence engaged.');
    } else {
      if (boostBurstActiveKey === dev.deviceKey) setBoostBurstActiveKey(null);
      if (boostBannerKey === dev.deviceKey) setBoostBannerKey(null);
      if (calloutSwapTimerRef.current !== null) window.clearTimeout(calloutSwapTimerRef.current);
      if (collapseTimerRef.current !== null) window.clearTimeout(collapseTimerRef.current);
      setCollapsingKey(dev.deviceKey);
      collapseTimerRef.current = window.setTimeout(() => {
        setCollapsingKey((curr) => (curr === dev.deviceKey ? null : curr));
      }, 340);
      showSnackbar(`Game Mode OFF for ${dev.displayName}.`);
    }
  };

  const handleRunMatcher = () => {
    const res = matchBluetoothDevice(knownDevices, matcherName, matcherMac, autoBindEnabled);
    setKnownDevices(res.updatedDevices);
    setLastMatch(res);
    simulateConnect(res.isUnknown ? KEY_UNKNOWN : res.device.deviceKey, matcherName, matcherMac);
  };

  const handleReset = () => {
    dismissPopup();
    if (boostBurstTimerRef.current !== null) window.clearTimeout(boostBurstTimerRef.current);
    if (boostBannerTimerRef.current !== null) window.clearTimeout(boostBannerTimerRef.current);
    if (calloutSwapTimerRef.current !== null) window.clearTimeout(calloutSwapTimerRef.current);
    if (collapseTimerRef.current !== null) window.clearTimeout(collapseTimerRef.current);
    setKnownDevices(createInitialKnownDevices());
    setSessions([]);
    setActiveKey(null);
    setActiveBtKey(null);
    setConnectedKeys([]);
    setConnectedStartMap({});
    setConnectedTotalMap({});
    setActiveUnknownDevice(null);
    setSelectedDetailKey(null);
    setGameModeKeys(new Set());
    setBoostTriggerId(0);
    setBoostBurstActiveKey(null);
    setBoostBannerKey(null);
    setCollapsingKey(null);
    setIsPlaybackActive(true);
    setLogsSubTab('activity');
    setRecentRssiSamples([]);
    setLastMatch(null);
    setLifecycleNote(null);
    setFallbackToast(null);
    setSnackbarMsg(null);
    setSectionTab('devices');
  };

  const groupedTree = useMemo(() => {
    const entries: TreeEntry[] = [
      ...PROJECT_FILES.map((f) => {
        const idx = f.path.lastIndexOf('/');
        return {
          path: f.path,
          name: f.name,
          folder: idx === -1 ? '(root)' : f.path.slice(0, idx),
          meta: `${f.lines}L`,
          selectablePath: f.path,
        };
      }),
      ...TRANSPARENT_PNG_ASSETS.map((a) => {
        const idx = a.zipPath.lastIndexOf('/');
        return {
          path: a.zipPath,
          name: a.zipPath.slice(idx + 1),
          folder: a.zipPath.slice(0, idx),
          meta: '512×512 PNG',
          selectablePath: null,
        };
      }),
    ];
    const map = new Map<string, TreeEntry[]>();
    for (const e of entries) {
      const list = map.get(e.folder) ?? [];
      list.push(e);
      map.set(e.folder, list);
    }
    return Array.from(map.entries()).sort((a, b) => a[0].localeCompare(b[0]));
  }, []);

  // Solar arc SVG points
  const arcX = 150 + 112 * Math.cos(Math.PI * (1 - solarArc.progress));
  const arcY = 92 - 68 * Math.sin(Math.PI * (1 - solarArc.progress));
  const maxTodayHour = Math.max(10, ...dashboard.hourlyToday);
  const maxYesterdayHour = Math.max(10, ...dashboard.hourlyYesterday);
  const plannerSlots = [
    { name: 'Morning', window: '5 AM – 12 PM', mins: dashboard.hourlyToday.slice(5, 12).reduce((a, b) => a + b, 0) },
    { name: 'Afternoon', window: '12 PM – 5 PM', mins: dashboard.hourlyToday.slice(12, 17).reduce((a, b) => a + b, 0) },
    { name: 'Evening', window: '5 PM – 9 PM', mins: dashboard.hourlyToday.slice(17, 21).reduce((a, b) => a + b, 0) },
    {
      name: 'Night',
      window: '9 PM – 5 AM',
      mins:
        dashboard.hourlyToday.slice(21, 24).reduce((a, b) => a + b, 0) +
        dashboard.hourlyToday.slice(0, 5).reduce((a, b) => a + b, 0),
    },
  ];

  return (
    <section id="preview" className="space-y-5">
      <div className="flex flex-col md:flex-row md:items-end justify-between gap-4">
        <div>
          <h2 className="text-xl font-semibold tracking-tight text-[#0F172A]">
            Practical Compose Preview
          </h2>
          <p className="mt-1 text-sm text-[#475569]">
            Live interactive preview of Joybeat v2: tap any device card to zoom into Device Details with persistent floating hero &amp; neon cyan/violet/mint Game Mode toggle, check Animated Battery labels (<span className="font-mono text-xs">Battery 84%</span> / <span className="font-mono text-xs">Battery --%</span>), switch Logs between <strong>Activity</strong> &amp; <strong>Game Mode</strong>, or simulate a <strong>+2h 15m</strong> continuous session.
          </p>
        </div>

        <button
          type="button"
          onClick={handleReset}
          className="inline-flex items-center gap-1.5 px-3 py-1.5 text-xs font-medium text-[#334155] bg-white border border-[#E2E8F0] rounded-lg hover:bg-[#F8FAFC] transition-colors whitespace-nowrap shrink-0 cursor-pointer self-start md:self-auto"
        >
          <RotateCcw className="w-3.5 h-3.5" aria-hidden="true" />
          Reset preview
        </button>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-12 gap-8 items-start">
        {/* LEFT: Interactive Android Material 3 Phone Frame */}
        <div className="lg:col-span-5 flex justify-center">
          <div className="relative w-full max-w-[358px] h-[712px] rounded-[36px] bg-[#0F172A] p-2.5 shadow-2xl">
            <div
              onPointerDown={markInteraction}
              onScroll={markInteraction}
              className="relative w-full h-full rounded-[28px] overflow-hidden flex flex-col transition-colors duration-300"
              style={{ backgroundColor: tk.canvas, color: tk.text }}
            >
              {/* Status Bar */}
              <div
                className="h-7 px-5 flex items-center justify-between text-[11px] font-medium shrink-0 tabular-nums"
                style={{ color: tk.muted }}
              >
                <span>{solarArc.currentTimeLabel}</span>
                <span>Offline · Material 3</span>
              </div>

              {/* Brand + Auto-Slide + Day/Night/Dark Toggle */}
              <div className="px-4 pt-1 pb-2.5 flex items-center justify-between gap-2 shrink-0">
                <div className="min-w-0">
                  <div className="text-[20px] font-semibold tracking-tight leading-tight">Joybeat</div>
                  <div className="text-[11px] truncate" style={{ color: tk.muted }}>
                    {activeKey ? 'Live audio session active' : serviceRunning ? 'Monitoring connected devices' : 'Monitor paused'}
                  </div>
                </div>
                <div className="flex items-center gap-1.5 shrink-0">
                  <button
                    type="button"
                    onClick={() => {
                      markInteraction();
                      setAutoSlide((v) => !v);
                    }}
                    className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-xl text-[11px] font-medium cursor-pointer border"
                    style={{
                      backgroundColor: autoSlide ? tk.accentSoft : tk.surface,
                      color: autoSlide ? tk.accent : tk.textSec,
                      borderColor: autoSlide ? tk.accent : tk.border,
                    }}
                  >
                    {autoSlide ? <Pause className="w-3 h-3" /> : <Play className="w-3 h-3" />}
                    {autoSlide ? 'Auto' : 'Paused'}
                  </button>
                  <button
                    type="button"
                    onClick={cycleTheme}
                    className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-xl text-[11px] font-medium cursor-pointer border"
                    style={{
                      backgroundColor: tk.surface,
                      color: tk.text,
                      borderColor: tk.border,
                    }}
                  >
                    {themeMode === 'day' ? (
                      <Sun className="w-3 h-3" />
                    ) : themeMode === 'night' ? (
                      <SunMoon className="w-3 h-3" />
                    ) : (
                      <Moon className="w-3 h-3" />
                    )}
                    {tk.label}
                  </button>
                </div>
              </div>

              {/* Horizontally Scrollable Top Section Bar */}
              <div className="flex items-center gap-2 px-4 pb-3 overflow-x-auto shrink-0">
                {SECTION_TABS.map((t) => {
                  const selected = sectionTab === t.id;
                  return (
                    <button
                      key={t.id}
                      type="button"
                      onClick={() => {
                        markInteraction();
                        setSectionTab(t.id);
                      }}
                      className="px-3.5 py-2 rounded-xl text-[12px] font-semibold whitespace-nowrap shrink-0 cursor-pointer border transition-colors"
                      style={{
                        backgroundColor: selected ? tk.text : tk.surface,
                        color: selected ? tk.canvas : tk.textSec,
                        borderColor: selected ? tk.text : tk.border,
                      }}
                    >
                      {t.label}
                    </button>
                  );
                })}
              </div>

              {/* Fallback Notification Banner when Overlay Permission is Off */}
              {fallbackToast && (
                <div
                  className="mx-4 mb-2 px-3 py-2 rounded-xl text-[11px] font-medium flex items-center gap-2 border shrink-0"
                  style={{ backgroundColor: tk.warnSoft, color: tk.warn, borderColor: tk.warn }}
                >
                  <Bell className="w-3.5 h-3.5 shrink-0" />
                  <span className="truncate">{fallbackToast}</span>
                </div>
              )}

              {/* Scrollable Section Body */}
              <div
                onScroll={markInteraction}
                className="relative z-0 isolate flex-1 overflow-y-auto px-4 pb-5 space-y-3.5"
              >
                {sectionTab === 'devices' && (
                  <>
                    {/* Side-by-side Hero Featured Card (tap to zoom into Device Details) */}
                    {featuredDevice && (() => {
                      const isDarkHero = themeMode !== 'day';
                      const heroAccent = getDeviceAccent(featuredDevice.deviceKey, isDarkHero);
                      const isHeroActive = activeKey === featuredDevice.deviceKey;
                      const isHeroWired = featuredDevice.connectionType === 'WIRED';
                      const isHeroGame = gameModeKeys.has(featuredDevice.deviceKey);
                      return (
                        <button
                          type="button"
                          onClick={() => {
                            markInteraction();
                            setSelectedDetailKey(featuredDevice.deviceKey);
                          }}
                          className="w-full text-left p-4 border flex items-center gap-3.5 cursor-pointer transition-all hover:opacity-95"
                          style={{
                            backgroundColor: tk.surface,
                            borderRadius: isHeroGame ? '14px' : '24px',
                            borderColor: isHeroGame
                              ? 'rgba(0, 240, 255, 0.72)'
                              : isHeroActive
                                ? heroAccent.primary
                                : `${heroAccent.primary}44`,
                            borderWidth: isHeroActive || isHeroGame ? '1.5px' : '1px',
                          }}
                        >
                          <div
                            className="w-24 h-24 flex items-center justify-center shrink-0"
                            style={{
                              backgroundColor: isHeroGame ? '#0D121F' : `${heroAccent.softBg}99`,
                              borderRadius: isHeroGame ? '10px' : '16px',
                            }}
                          >
                            <DeviceArtwork
                              device={featuredDevice}
                              active={isHeroActive || isHeroGame}
                              isDark={isDarkHero || isHeroGame}
                              sizeClass="w-[74px] h-[74px]"
                            />
                          </div>
                          <div className="min-w-0 flex-1 space-y-1.5">
                            <div className="flex items-center gap-1.5 flex-wrap">
                              <span
                                className="w-2 h-2 rounded-full shrink-0"
                                style={{
                                  backgroundColor: isHeroGame
                                    ? '#00F0FF'
                                    : isHeroActive
                                      ? heroAccent.primary
                                      : tk.muted,
                                }}
                              />
                              <span
                                className="text-[11px] font-medium"
                                style={{
                                  color: isHeroActive ? heroAccent.primary : tk.muted,
                                }}
                              >
                                {isHeroActive ? 'Connected Now' : 'Standby'}
                              </span>
                              {isHeroGame && <GameModeMicroBadge />}
                            </div>
                            <div className="text-[15px] font-semibold leading-tight truncate">
                              {featuredDevice.displayName}
                            </div>
                            <div className="text-[11px] truncate" style={{ color: tk.muted }}>
                              Tap for details &amp; Game Mode
                            </div>
                            <div className="flex items-center gap-1.5 flex-wrap pt-0.5 tabular-nums">
                              <span
                                className="px-2 py-1 rounded-lg inline-flex items-center"
                                style={{ backgroundColor: tk.surfaceAlt }}
                              >
                                <AnimatedBatteryIndicator
                                  batteryPct={isHeroWired ? null : featuredDevice.lastBatteryPct}
                                  isWired={isHeroWired}
                                  isActive={isHeroActive}
                                  isDark={isDarkHero}
                                />
                              </span>
                              <span
                                className="px-2 py-1 rounded-lg text-[10px] font-medium"
                                style={{ backgroundColor: tk.surfaceAlt, color: tk.textSec }}
                              >
                                Vol {volumePct}%
                              </span>
                            </div>
                          </div>
                        </button>
                      );
                    })()}

                    {/* Quick real summary tiles */}
                    <div className="grid grid-cols-3 gap-2 tabular-nums">
                      {[
                        { label: '24h Listen', value: formatDuration(dashboard.total24h) },
                        { label: 'Connects', value: String(dashboard.totalConnects) },
                        { label: 'Drops', value: String(dashboard.totalDrops) },
                      ].map((tile) => (
                        <div
                          key={tile.label}
                          className="rounded-2xl p-2.5 border"
                          style={{ backgroundColor: tk.surface, borderColor: tk.border }}
                        >
                          <div className="text-[10px]" style={{ color: tk.muted }}>
                            {tile.label}
                          </div>
                          <div className="text-[13px] font-semibold mt-0.5">{tile.value}</div>
                        </div>
                      ))}
                    </div>

                    {/* Devices Deck Header (STRICTLY NO Test button) */}
                    <div className="flex items-center justify-between pt-1">
                      <div>
                        <div className="text-[15px] font-semibold">Your Audio Deck</div>
                        <div className="text-[11px]" style={{ color: tk.muted }}>
                          {verticalDeck ? 'Vertical stack' : 'Swipe horizontally to compare'}
                        </div>
                      </div>
                      <button
                        type="button"
                        onClick={() => setVerticalDeck((v) => !v)}
                        aria-label="Toggle deck layout"
                        className="w-9 h-9 rounded-xl border flex items-center justify-center cursor-pointer"
                        style={{ backgroundColor: tk.surface, borderColor: tk.border, color: tk.text }}
                      >
                        {verticalDeck ? <LayoutGrid className="w-4 h-4" /> : <Rows3 className="w-4 h-4" />}
                      </button>
                    </div>

                    {/* Devices Cards with 5 stacked metrics (tap any card for zoom-in Device Details) */}
                    <div
                      className={
                        verticalDeck
                          ? 'space-y-3'
                          : 'flex gap-3 overflow-x-auto pb-2 snap-x snap-mandatory'
                      }
                    >
                      {deckDevices.map((dev) => {
                        const agg = computeDeviceAgg(sessions, dev.deviceKey, nowMs);
                        const isConn = activeKey === dev.deviceKey;
                        const isWired = dev.connectionType === 'WIRED';
                        const isDarkCard = themeMode !== 'day';
                        const isGame = gameModeKeys.has(dev.deviceKey);
                        const devAccent = getDeviceAccent(dev.deviceKey, isDarkCard);
                        return (
                          <button
                            type="button"
                            key={dev.deviceKey}
                            onClick={() => {
                              markInteraction();
                              setSelectedDetailKey(dev.deviceKey);
                            }}
                            className={`text-left p-4 border space-y-2.5 cursor-pointer transition-all hover:opacity-95 ${
                              verticalDeck ? 'w-full' : 'w-[264px] shrink-0 snap-start'
                            }`}
                            style={{
                              backgroundColor: tk.surface,
                              borderRadius: isGame ? '12px' : '18px',
                              borderColor: isGame
                                ? 'rgba(0, 240, 255, 0.65)'
                                : isConn
                                  ? devAccent.primary
                                  : `${devAccent.primary}40`,
                              borderWidth: isConn || isGame ? '1.5px' : '1px',
                            }}
                          >
                            <div className="flex items-center gap-3">
                              <DeviceArtwork device={dev} active={isConn || isGame} isDark={isDarkCard} sizeClass="w-12 h-12" />
                              <div className="min-w-0 flex-1 space-y-1">
                                <div className="flex items-center gap-1.5 min-w-0">
                                  <span className="text-[14px] font-semibold truncate">{dev.displayName}</span>
                                  {isGame && <GameModeMicroBadge />}
                                </div>
                                <AnimatedBatteryIndicator
                                  batteryPct={isWired ? null : dev.lastBatteryPct}
                                  isWired={isWired}
                                  isActive={isConn}
                                  isDark={isDarkCard}
                                />
                              </div>
                            </div>

                            <div className="h-px" style={{ backgroundColor: tk.border }} />

                            <div className="space-y-2 text-[12px] tabular-nums">
                              <div className="flex justify-between">
                                <span style={{ color: tk.muted }}>Connects</span>
                                <span className="font-semibold">{agg.connects}</span>
                              </div>
                              <div className="flex justify-between">
                                <span style={{ color: tk.muted }}>Drops</span>
                                <span className="font-semibold">{agg.drops}</span>
                              </div>
                              <div className="flex justify-between">
                                <span style={{ color: tk.muted }}>Sessions</span>
                                <span className="font-semibold">{agg.sessionCount}</span>
                              </div>
                              <div className="flex justify-between gap-2">
                                <span style={{ color: tk.muted }}>Signal</span>
                                <span className="font-semibold truncate">
                                  {isWired ? WIRED_LABEL : formatSignalLabel(agg.lastRssi, false)}
                                </span>
                              </div>
                              <div className="flex justify-between gap-2">
                                <span style={{ color: tk.muted }}>First / 24h</span>
                                <span className="font-semibold truncate">
                                  {formatDuration(agg.firstSessionMs)} · {formatDuration(agg.last24hMs)}
                                </span>
                              </div>
                            </div>
                          </button>
                        );
                      })}
                    </div>
                  </>
                )}

                {sectionTab === 'graphs' && (
                  <>
                    {/* Solar Arc Card */}
                    <div
                      className="rounded-3xl p-4 border space-y-2"
                      style={{ backgroundColor: tk.surface, borderColor: tk.border }}
                    >
                      <div className="flex items-start justify-between">
                        <div>
                          <div className="text-[14px] font-semibold">
                            {solarArc.isDaylight ? 'Daylight Rhythm' : 'Night Rhythm'}
                          </div>
                          <div className="text-[11px] tabular-nums" style={{ color: tk.muted }}>
                            Local clock · {solarArc.currentTimeLabel}
                          </div>
                        </div>
                        <span
                          className="px-2 py-0.5 rounded-lg text-[10px] font-medium"
                          style={{
                            backgroundColor: solarArc.isDaylight ? tk.warnSoft : tk.surfaceAlt,
                            color: solarArc.isDaylight ? tk.warn : tk.textSec,
                          }}
                        >
                          {solarArc.isDaylight ? 'Sun Above' : 'After Sunset'}
                        </span>
                      </div>
                      <svg viewBox="0 0 300 108" className="w-full h-24">
                        <line x1="28" y1="92" x2="272" y2="92" stroke={tk.border} strokeWidth="2" />
                        <path
                          d="M 38 92 A 112 68 0 0 1 262 92"
                          fill="none"
                          stroke={tk.border}
                          strokeWidth="2.5"
                          strokeDasharray="6 6"
                        />
                        <circle
                          cx={arcX}
                          cy={arcY}
                          r="12"
                          fill={solarArc.isDaylight ? '#F59E0B' : '#818CF8'}
                          fillOpacity="0.22"
                        />
                        <circle
                          cx={arcX}
                          cy={arcY}
                          r="6"
                          fill={solarArc.isDaylight ? '#F59E0B' : '#818CF8'}
                        />
                      </svg>
                      <div className="flex justify-between text-[11px] tabular-nums">
                        <div>
                          <div style={{ color: tk.muted }}>Sunrise</div>
                          <div className="font-semibold">{solarArc.sunriseLabel}</div>
                        </div>
                        <div className="text-right">
                          <div style={{ color: tk.muted }}>Sunset</div>
                          <div className="font-semibold">{solarArc.sunsetLabel}</div>
                        </div>
                      </div>
                    </div>

                    {/* Two-Day Split: Today & Yesterday 24h Activity */}
                    <div className="flex items-center justify-between pt-0.5">
                      <span className="text-[12px] font-semibold">24-Hour Listening Activity</span>
                      <span
                        className="px-2 py-0.5 rounded-lg text-[10px] font-medium"
                        style={{ backgroundColor: tk.surfaceAlt, color: tk.muted }}
                      >
                        48h auto-delete
                      </span>
                    </div>

                    {[
                      {
                        title: 'Today · 24h Activity',
                        subtitle: 'Minutes per hour by device',
                        totalMs: dashboard.todayMs,
                        hourly: dashboard.hourlyToday,
                        byDevice: dashboard.hourlyTodayByDevice,
                        peak: maxTodayHour,
                      },
                      {
                        title: 'Yesterday · 24h Activity',
                        subtitle: 'Previous local day breakdown',
                        totalMs: dashboard.yesterdayMs,
                        hourly: dashboard.hourlyYesterday,
                        byDevice: dashboard.hourlyYesterdayByDevice,
                        peak: maxYesterdayHour,
                      },
                    ].map((chart) => (
                      <div
                        key={chart.title}
                        className="rounded-3xl p-4 border space-y-2.5"
                        style={{ backgroundColor: tk.surface, borderColor: tk.border }}
                      >
                        <div className="flex items-end justify-between">
                          <div>
                            <div className="text-[14px] font-semibold">{chart.title}</div>
                            <div className="text-[11px]" style={{ color: tk.muted }}>
                              {chart.subtitle}
                            </div>
                          </div>
                          <span className="text-[12px] font-semibold tabular-nums" style={{ color: tk.accent }}>
                            {formatDuration(chart.totalMs)}
                          </span>
                        </div>
                        <div className="h-24 flex items-end gap-1 pt-2">
                          {chart.hourly.map((_, hr) => {
                            const seriesOrder = [KEY_ZEB_THUNDER, KEY_NORD_BUDS, KEY_MAKPOWER];
                            const isDarkChart = themeMode !== 'day';
                            const totalHr = seriesOrder.reduce(
                              (sum, k) => sum + (chart.byDevice[k]?.[hr] ?? 0),
                              0,
                            );
                            return (
                              <div
                                key={hr}
                                title={`${hr}:00 · ${formatPlannerDuration(totalHr)}`}
                                className="flex-1 h-full flex flex-col justify-end gap-[1px]"
                              >
                                {totalHr <= 0 ? (
                                  <div
                                    className="w-full rounded-sm"
                                    style={{ height: '6%', backgroundColor: tk.surfaceAlt }}
                                  />
                                ) : (
                                  seriesOrder.map((k) => {
                                    const m = chart.byDevice[k]?.[hr] ?? 0;
                                    if (m <= 0) return null;
                                    const segPct = Math.max(8, Math.round((m / chart.peak) * 100));
                                    return (
                                      <div
                                        key={k}
                                        className="w-full rounded-[2px] transition-all"
                                        style={{
                                          height: `${segPct}%`,
                                          backgroundColor: getDeviceAccent(k, isDarkChart).primary,
                                        }}
                                      />
                                    );
                                  })
                                )}
                              </div>
                            );
                          })}
                        </div>
                        <div className="flex items-center gap-3 flex-wrap pt-0.5">
                          {[
                            { key: KEY_ZEB_THUNDER, label: 'Zeb-Thunder' },
                            { key: KEY_NORD_BUDS, label: 'Buds Pro 3' },
                            { key: KEY_MAKPOWER, label: 'Makpower' },
                          ].map((s) => (
                            <div key={s.key} className="inline-flex items-center gap-1.5 text-[10px]" style={{ color: tk.textSec }}>
                              <span
                                className="w-2 h-2 rounded-full"
                                style={{ backgroundColor: getDeviceAccent(s.key, themeMode !== 'day').primary }}
                              />
                              {s.label}
                            </div>
                          ))}
                        </div>
                        <div className="flex justify-between text-[10px] tabular-nums" style={{ color: tk.muted }}>
                          <span>12 AM</span>
                          <span>6 AM</span>
                          <span>12 PM</span>
                          <span>6 PM</span>
                          <span>11 PM</span>
                        </div>
                      </div>
                    ))}

                    {/* Daily Listening Planner */}
                    <div
                      className="rounded-3xl p-4 border space-y-2"
                      style={{ backgroundColor: tk.surface, borderColor: tk.border }}
                    >
                      <div className="flex items-center justify-between mb-1">
                        <div className="text-[14px] font-semibold">Daily Listening Planner</div>
                        <span className="text-[10px]" style={{ color: tk.muted }}>Today</span>
                      </div>
                      {plannerSlots.map((slot) => (
                        <div
                          key={slot.name}
                          className="rounded-xl px-3 py-2.5 flex items-center justify-between text-[12px]"
                          style={{ backgroundColor: tk.surfaceAlt }}
                        >
                          <div>
                            <div className="font-semibold">{slot.name}</div>
                            <div className="text-[10px] tabular-nums" style={{ color: tk.muted }}>
                              {slot.window}
                            </div>
                          </div>
                          <span
                            className="font-semibold tabular-nums text-[11px]"
                            style={{ color: slot.mins > 0 ? tk.accent : tk.muted }}
                          >
                            {slot.mins > 0 ? formatPlannerDuration(slot.mins) : 'No sessions'}
                          </span>
                        </div>
                      ))}
                    </div>
                  </>
                )}

                {sectionTab === 'logs' && (() => {
                  const gameLogs = sessions.filter((s) => s.gameModeActive);
                  const shownLogs = logsSubTab === 'game' ? gameLogs : sessions;
                  const totalShownMs = shownLogs.reduce(
                    (acc, s) => acc + (s.endMs === null ? Math.max(0, nowMs - s.startMs) : s.durationMs),
                    0,
                  );
                  return (
                    <>
                      <div className="flex items-center justify-between">
                        <div className="text-[15px] font-semibold">
                          {logsSubTab === 'game' ? 'Game Mode Logs' : 'Activity History'}
                        </div>
                        <span
                          className="px-2 py-0.5 rounded-lg text-[10px] font-medium"
                          style={{ backgroundColor: tk.surfaceAlt, color: tk.muted }}
                        >
                          48h auto-delete
                        </span>
                      </div>

                      {/* Sub-tabs: Activity | Game Mode */}
                      <div className="grid grid-cols-2 gap-2">
                        <button
                          type="button"
                          onClick={() => {
                            markInteraction();
                            setLogsSubTab('activity');
                          }}
                          className="px-3 py-2 rounded-xl text-[12px] font-semibold inline-flex items-center justify-center gap-1.5 border cursor-pointer"
                          style={{
                            backgroundColor: logsSubTab === 'activity' ? tk.text : tk.surface,
                            color: logsSubTab === 'activity' ? tk.canvas : tk.textSec,
                            borderColor: logsSubTab === 'activity' ? tk.text : tk.border,
                          }}
                        >
                          Activity
                          <span className="text-[10px] opacity-80 tabular-nums">{sessions.length}</span>
                        </button>
                        <button
                          type="button"
                          onClick={() => {
                            markInteraction();
                            setLogsSubTab('game');
                          }}
                          className="px-3 py-2 text-[12px] font-semibold inline-flex items-center justify-center gap-1.5 border cursor-pointer"
                          style={{
                            borderRadius: logsSubTab === 'game' ? '10px' : '12px',
                            backgroundColor: logsSubTab === 'game' ? '#0D121F' : tk.surface,
                            color: logsSubTab === 'game' ? '#00F0FF' : tk.textSec,
                            borderColor: logsSubTab === 'game' ? 'rgba(0, 240, 255, 0.78)' : tk.border,
                          }}
                        >
                          <Gamepad2 className="w-3.5 h-3.5" />
                          Game Mode
                          <span
                            className="text-[10px] font-bold tabular-nums"
                            style={{ color: logsSubTab === 'game' ? '#22FF88' : tk.muted }}
                          >
                            {gameLogs.length}
                          </span>
                        </button>
                      </div>

                      {/* Summary Banner */}
                      <div
                        className="px-3.5 py-2.5 border flex items-center justify-between tabular-nums"
                        style={{
                          borderRadius: logsSubTab === 'game' ? '10px' : '14px',
                          backgroundColor: logsSubTab === 'game' ? '#0D121F' : tk.surface,
                          borderColor: logsSubTab === 'game' ? 'rgba(0, 240, 255, 0.45)' : tk.border,
                        }}
                      >
                        <div>
                          <div
                            className="text-[10px]"
                            style={{ color: logsSubTab === 'game' ? '#9FB6CC' : tk.muted }}
                          >
                            {logsSubTab === 'game' ? 'Gaming Sessions' : 'Total Sessions'}
                          </div>
                          <div
                            className="text-[14px] font-bold"
                            style={{ color: logsSubTab === 'game' ? '#00F0FF' : tk.text }}
                          >
                            {shownLogs.length}
                          </div>
                        </div>
                        <div className="text-right">
                          <div
                            className="text-[10px]"
                            style={{ color: logsSubTab === 'game' ? '#9FB6CC' : tk.muted }}
                          >
                            Cumulative Duration
                          </div>
                          <div
                            className="text-[14px] font-bold"
                            style={{ color: logsSubTab === 'game' ? '#22FF88' : tk.accent }}
                          >
                            {formatDuration(totalShownMs)}
                          </div>
                        </div>
                      </div>

                      {shownLogs.length === 0 ? (
                        <div
                          className="rounded-2xl p-5 border space-y-1.5"
                          style={{ backgroundColor: tk.surface, borderColor: tk.border }}
                        >
                          <div className="text-[14px] font-semibold">
                            {logsSubTab === 'game' ? 'No Game Mode sessions yet' : 'No listening sessions yet'}
                          </div>
                          <div className="text-[12px] leading-relaxed" style={{ color: tk.muted }}>
                            {logsSubTab === 'game'
                              ? 'Tap any device card and toggle Game Mode ON to tag gaming sessions here automatically.'
                              : 'Use the Event Triggers on the right to simulate a connect, disconnect, or +2h 15m continuous session.'}
                          </div>
                        </div>
                      ) : (
                        (() => {
                          const groups: { header: string; items: PreviewSession[] }[] = [];
                          const sorted = [...shownLogs].sort((a, b) => b.startMs - a.startMs);
                          for (const log of sorted) {
                            const hdr = dateGroupHeader(log.startMs, nowMs);
                            const existing = groups.find((g) => g.header === hdr);
                            if (existing) existing.items.push(log);
                            else groups.push({ header: hdr, items: [log] });
                          }
                          return groups.map((group) => (
                            <div key={group.header} className="space-y-2">
                              <div className="flex items-center gap-2 pt-1">
                                <span
                                  className="text-[10px] font-bold tracking-[0.08em] uppercase shrink-0"
                                  style={{ color: tk.textSec }}
                                >
                                  {group.header}
                                </span>
                                <span
                                  className="flex-1 h-px"
                                  style={{ backgroundColor: tk.border }}
                                />
                                <span
                                  className="text-[10px] font-medium tabular-nums shrink-0"
                                  style={{ color: tk.muted }}
                                >
                                  {group.items.length}
                                </span>
                              </div>
                              {group.items.map((log) => {
                                const isActive = log.endMs === null && serviceRunning;
                                const isUnknown = !log.isKnown || log.deviceKey === KEY_UNKNOWN;
                                const isWired = log.connectionType === 'WIRED';
                                const dur =
                                  log.endMs === null
                                    ? serviceRunning
                                      ? Math.max(0, nowMs - log.startMs)
                                      : log.durationMs
                                    : log.durationMs;
                                const logAccent = getDeviceAccent(log.deviceKey, themeMode !== 'day');
                                const signalText = isWired
                                  ? WIRED_LABEL
                                  : isActive
                                    ? formatSignalLabel(log.lastRssiDbm, false, true)
                                    : log.lastRssiDbm !== null
                                      ? formatSignalLabel(log.lastRssiDbm, false, true)
                                      : NOT_CONNECTED_LABEL;
                                return (
                                  <div
                                    key={log.id}
                                    className="p-4 border space-y-2"
                                    style={{
                                      borderRadius: log.gameModeActive ? '12px' : '18px',
                                      backgroundColor: tk.surface,
                                      borderColor: log.gameModeActive
                                        ? 'rgba(0, 240, 255, 0.55)'
                                        : isUnknown
                                          ? `${tk.text}44`
                                          : `${logAccent.primary}44`,
                                    }}
                                  >
                                    <div className="flex items-center justify-between gap-2">
                                      <span className="inline-flex items-center gap-1.5 text-[13px] font-semibold min-w-0">
                                        <span
                                          className="w-2 h-2 rounded-full shrink-0"
                                          style={{ backgroundColor: log.gameModeActive ? '#00F0FF' : logAccent.primary }}
                                        />
                                        <span className="truncate">
                                          {isUnknown ? 'Srikn, this is not your device' : log.deviceName}
                                        </span>
                                        {log.gameModeActive && <GameModeMicroBadge />}
                                      </span>
                                      <span
                                        className="px-2 py-0.5 rounded-lg text-[10px] font-semibold shrink-0"
                                        style={{
                                          backgroundColor: isActive ? logAccent.primary : logAccent.softBg,
                                          color: isActive ? logAccent.onPrimary : logAccent.primary,
                                        }}
                                      >
                                        {isUnknown
                                          ? 'Unknown alert'
                                          : isActive
                                            ? 'Active'
                                            : formatDropReasonLabel(log.disconnectReasonProxy)}
                                      </span>
                                    </div>
                                    <div className="flex justify-between text-[11px] tabular-nums" style={{ color: tk.muted }}>
                                      <span>{formatTimestamp(log.startMs)}</span>
                                      <span
                                        className="font-semibold"
                                        style={{ color: isActive ? logAccent.primary : tk.textSec }}
                                      >
                                        Duration: {formatDuration(dur)}
                                      </span>
                                    </div>
                                    <div className="flex items-center justify-between gap-2 text-[11px] tabular-nums" style={{ color: tk.muted }}>
                                      <AnimatedBatteryIndicator
                                        batteryPct={isWired ? null : log.batteryPct}
                                        isWired={isWired}
                                        isActive={isActive}
                                        isDark={themeMode !== 'day'}
                                      />
                                      <span className="truncate">
                                        Vol {log.avgVolumePct}% · {signalText}
                                      </span>
                                    </div>
                                  </div>
                                );
                              })}
                            </div>
                          ));
                        })()
                      )}
                    </>
                  );
                })()}

                {sectionTab === 'diagnostics' && (
                  <>
                    <div className="text-[15px] font-semibold">Permissions &amp; Health</div>
                    {[
                      {
                        title: 'Bluetooth Access & Scan',
                        desc: 'Detects headphones, battery %, and RSSI without location tracking.',
                        ok: permBluetooth && btEnabled,
                        status: !permBluetooth ? 'Needed' : !btEnabled ? 'BT Off' : 'Ready',
                        icon: <Bluetooth className="w-4 h-4" />,
                        onClick: () => {
                          if (!permBluetooth) setPermBluetooth(true);
                          else handleToggleBluetooth();
                        },
                      },
                      {
                        title: 'Notifications',
                        desc: 'Delivers connect/disconnect alerts when overlay is disabled.',
                        ok: permNotif,
                        status: permNotif ? 'Allowed' : 'Needed',
                        icon: <Bell className="w-4 h-4" />,
                        onClick: () => setPermNotif((v) => !v),
                      },
                      {
                        title: 'Screen Pop-Up Overlay',
                        desc: 'Shows the floating animated card over other apps.',
                        ok: permOverlay,
                        status: permOverlay ? 'Allowed' : 'Needed',
                        icon: <Layers className="w-4 h-4" />,
                        onClick: () => setPermOverlay((v) => !v),
                      },
                    ].map((p) => (
                      <div
                        key={p.title}
                        className="rounded-2xl p-3.5 border space-y-1.5 cursor-pointer"
                        style={{ backgroundColor: tk.surface, borderColor: p.ok ? tk.border : tk.warn }}
                        onClick={p.onClick}
                      >
                        <div className="flex items-center justify-between gap-2">
                          <div className="flex items-center gap-2 min-w-0">
                            <span
                              className="w-7 h-7 rounded-lg flex items-center justify-center shrink-0"
                              style={{
                                backgroundColor: p.ok ? tk.accentSoft : tk.warnSoft,
                                color: p.ok ? tk.accent : tk.warn,
                              }}
                            >
                              {p.ok ? <CheckCircle2 className="w-4 h-4" /> : p.icon}
                            </span>
                            <span className="text-[13px] font-semibold truncate">{p.title}</span>
                          </div>
                          <span
                            className="px-2 py-0.5 rounded-lg text-[10px] font-semibold shrink-0"
                            style={{
                              backgroundColor: p.ok ? tk.accentSoft : tk.warnSoft,
                              color: p.ok ? tk.accent : tk.warn,
                            }}
                          >
                            {p.status}
                          </span>
                        </div>
                        <p className="text-[11px] leading-snug" style={{ color: tk.muted }}>
                          {p.desc}
                        </p>
                      </div>
                    ))}

                    <div
                      className="rounded-2xl p-3.5 border space-y-2"
                      style={{ backgroundColor: tk.surface, borderColor: tk.border }}
                    >
                      <div className="flex items-center justify-between text-[12px]">
                        <span className="inline-flex items-center gap-1.5 font-semibold">
                          <Volume2 className="w-4 h-4" style={{ color: tk.accent }} />
                          Media Volume
                        </span>
                        <span className="font-semibold tabular-nums" style={{ color: tk.accent }}>
                          {volumePct}%
                        </span>
                      </div>
                      <div className="flex items-center justify-between text-[12px]">
                        <span className="inline-flex items-center gap-1.5 font-semibold">
                          <Shield className="w-4 h-4" style={{ color: tk.muted }} />
                          Smart Device Memory
                        </span>
                        <span className="font-semibold" style={{ color: tk.accent }}>
                          Active
                        </span>
                      </div>
                      <p className="text-[10px] leading-snug" style={{ color: tk.muted }}>
                        Remembers your OnePlus Buds Pro 3, Zebronics Zeb-Thunder, and Makpower headset automatically—even if you rename them in phone settings.
                      </p>
                    </div>
                  </>
                )}
              </div>

              {/* Slim Always-Accessible Bottom Output Switcher Bar (in flex flow — never overlaps cards or tabs) */}
              {(() => {
                const isDarkBar = themeMode !== 'day';
                const activeGreen = isDarkBar ? '#22C55E' : '#16A34A';
                const activeGreenSoft = isDarkBar ? '#0E2A1A' : '#DCFCE7';
                const connBlue = isDarkBar ? '#60A5FA' : '#2563EB';
                const connBlueSoft = isDarkBar ? '#11223F' : '#DBEAFE';
                const orderedRoutes: PreviewDevice[] = [
                  ...knownDevices.filter((d) => d.deviceKey === KEY_NORD_BUDS),
                  ...knownDevices.filter((d) => d.deviceKey === KEY_ZEB_THUNDER),
                  ...knownDevices.filter((d) => d.deviceKey === KEY_MAKPOWER),
                  ...(activeUnknownDevice && connectedKeys.includes(KEY_UNKNOWN) ? [activeUnknownDevice] : []),
                ];
                return (
                  <div
                    className="relative z-20 shrink-0 border-t px-2.5 py-2 flex items-center gap-2"
                    style={{ backgroundColor: tk.surface, borderColor: tk.border }}
                  >
                    <button
                      type="button"
                      onClick={cycleOutputSwitcher}
                      className="inline-flex items-center gap-1 px-2.5 py-1.5 rounded-[10px] text-[10px] font-semibold whitespace-nowrap shrink-0 cursor-pointer transition-opacity hover:opacity-90"
                      style={{ backgroundColor: tk.text, color: tk.canvas }}
                    >
                      <ArrowLeftRight className="w-3 h-3 shrink-0" />
                      Switch Output
                    </button>
                    <div className="flex-1 flex items-center gap-1.5 overflow-x-auto min-w-0 pb-0.5">
                      {orderedRoutes.map((route) => {
                        const isRouteActive = activeKey === route.deviceKey;
                        const isRouteConn = !isRouteActive && connectedKeys.includes(route.deviceKey);
                        const label =
                          route.connectionType === 'WIRED' ? 'Wired' : route.displayName;
                        const connLive =
                          isRouteActive || isRouteConn
                            ? Math.max(0, nowMs - (connectedStartMap[route.deviceKey] ?? nowMs))
                            : connectedTotalMap[route.deviceKey] ?? 0;
                        return (
                          <button
                            key={route.deviceKey}
                            type="button"
                            onClick={() => switchActiveOutput(route.deviceKey)}
                            title={
                              isRouteActive || isRouteConn
                                ? `Connected ${formatDuration(connLive)}`
                                : `Tap to switch to ${label}`
                            }
                            className="inline-flex items-center gap-1 px-2 py-1 rounded-[10px] text-[10px] whitespace-nowrap shrink-0 border cursor-pointer transition-colors"
                            style={{
                              backgroundColor: isRouteActive
                                ? activeGreenSoft
                                : isRouteConn
                                  ? connBlueSoft
                                  : tk.surfaceAlt,
                              borderColor: isRouteActive
                                ? `${activeGreen}AA`
                                : isRouteConn
                                  ? `${connBlue}77`
                                  : tk.border,
                              color: isRouteActive
                                ? activeGreen
                                : isRouteConn
                                  ? connBlue
                                  : tk.textSec,
                            }}
                          >
                            <span
                              className="w-1.5 h-1.5 rounded-full shrink-0"
                              style={{
                                backgroundColor: isRouteActive
                                  ? activeGreen
                                  : isRouteConn
                                    ? connBlue
                                    : tk.muted,
                              }}
                            />
                            <span className={isRouteActive || isRouteConn ? 'font-semibold' : 'font-medium'}>
                              {label}
                            </span>
                            {isRouteActive && (
                              <span
                                className="px-1 py-px rounded-[4px] text-[8px] font-bold text-white leading-tight"
                                style={{ backgroundColor: activeGreen }}
                              >
                                Active
                              </span>
                            )}
                            {isRouteConn && (
                              <span className="text-[8px] font-semibold" style={{ color: connBlue }}>
                                Connected
                              </span>
                            )}
                          </button>
                        );
                      })}
                    </div>
                  </div>
                );
              })()}

              {/* Smooth Zoom-In Device Details Overlay with Persistent Floating Effect & Anime HUD Game Mode */}
              {selectedDetailDevice && (() => {
                const dev = selectedDetailDevice;
                const isGame = gameModeKeys.has(dev.deviceKey);
                const isBtConnected = connectedKeys.includes(dev.deviceKey);
                const isActiveOut = activeKey === dev.deviceKey;
                const isConn = isBtConnected || isActiveOut;
                const isWired = dev.connectionType === 'WIRED';
                const agg = computeDeviceAgg(sessions, dev.deviceKey, nowMs);
                const activeSess = sessions.find((s) => s.deviceKey === dev.deviceKey && s.endMs === null);
                const isActivelyPlaying = isActiveOut && serviceRunning && isPlaybackActive;
                const liveActiveDur =
                  activeSess && isActivelyPlaying
                    ? activeSess.durationMs + Math.max(0, nowMs - activeSess.startMs)
                    : activeSess?.durationMs ?? 0;
                const liveConnDur =
                  isConn && serviceRunning
                    ? Math.max(0, nowMs - (connectedStartMap[dev.deviceKey] ?? nowMs))
                    : 0;
                const totalConnectedMs = (connectedTotalMap[dev.deviceKey] ?? 0) + liveConnDur;
                const totalActiveMs = sessions
                  .filter((s) => s.deviceKey === dev.deviceKey)
                  .reduce(
                    (sum, s) =>
                      sum +
                      (s.endMs === null
                        ? isActivelyPlaying
                          ? s.durationMs + Math.max(0, nowMs - s.startMs)
                          : s.durationMs
                        : s.durationMs),
                    0,
                  );
                const devAccent = getDeviceAccent(dev.deviceKey, themeMode !== 'day');
                const detailBg = isGame ? '#070A12' : tk.canvas;
                const cardBg = isGame ? '#0D121F' : tk.surface;
                const subBg = isGame ? '#12192B' : tk.surfaceAlt;
                const inkMain = isGame ? '#F3FAFF' : tk.text;
                const inkSub = isGame ? '#9FB6CC' : tk.muted;
                const accentMain = isGame ? '#00F0FF' : devAccent.primary;
                const effBattery = isWired ? null : (activeSess?.batteryPct ?? dev.lastBatteryPct);
                const radius = isGame ? '10px' : '22px';
                const hudRunning = isGame && serviceRunning;
                const devBurstSeq = boostTriggerId;
                const isBursting = isGame && boostBurstActiveKey === dev.deviceKey;
                const isBannerShowing = isGame && boostBannerKey === dev.deviceKey;
                const isCollapsing = !isGame && collapsingKey === dev.deviceKey;
                const signalTelemetry = isWired
                  ? WIRED_LABEL
                  : !isConn
                    ? NOT_CONNECTED_LABEL
                    : (activeSess?.lastRssiDbm ?? currentRssi) !== null
                      ? formatSignalDetailed(
                          activeSess?.lastRssiDbm ?? currentRssi,
                          activeSess?.proximityTrend ?? agg.lastTrend,
                          false,
                          true,
                        )
                      : RSSI_UNAVAILABLE_OEM;

                const renderSubHeader = (label: string) => (
                  <div className="flex items-center gap-2 pt-0.5">
                    <span
                      className="text-[9px] font-bold tracking-[0.12em] uppercase shrink-0"
                      style={{ color: accentMain }}
                    >
                      {label}
                    </span>
                    <span
                      className="flex-1 h-px"
                      style={{ backgroundColor: isGame ? 'rgba(0,240,255,0.22)' : tk.border }}
                    />
                  </div>
                );

                return (
                  <div
                    className="anim-zoom-in absolute inset-0 z-40 flex flex-col overflow-hidden transition-colors duration-300"
                    style={{ backgroundColor: detailBg, color: inkMain }}
                  >
                    {/* Ambient Anime HUD glows, device-accent halo & 220ms entry scanline wipe when Game Mode is ON */}
                    {isGame && (
                      <div aria-hidden="true" className="pointer-events-none absolute inset-0 overflow-hidden">
                        <div
                          className={`anim-gaming-glow absolute -top-12 left-1/2 -translate-x-1/2 w-72 h-72 rounded-full ${!hudRunning ? 'anim-paused' : ''}`}
                          style={{
                            background: `radial-gradient(circle, ${devAccent.primary}38 0%, rgba(0,240,255,0.16) 44%, rgba(139,92,246,0.08) 65%, transparent 78%)`,
                          }}
                        />
                        <div
                          className={`anim-gaming-glow absolute -bottom-16 -right-10 w-56 h-56 rounded-full ${!hudRunning ? 'anim-paused' : ''}`}
                          style={{
                            background: 'radial-gradient(circle, rgba(34,255,136,0.16) 0%, transparent 70%)',
                          }}
                        />
                        <div
                          className={`anim-gaming-scan absolute inset-x-0 h-[1.5px] ${!hudRunning ? 'anim-paused' : ''}`}
                          style={{
                            background: `linear-gradient(90deg, transparent 0%, ${devAccent.primary}55 30%, rgba(0,240,255,0.45) 50%, transparent 100%)`,
                          }}
                        />
                        {/* Crisp 220ms Anime HUD Entry Wipe */}
                        <div
                          key={`hud-wipe-${dev.deviceKey}-${devBurstSeq}`}
                          className="anim-hud-wipe absolute inset-x-0 top-0 h-20"
                          style={{
                            background: `linear-gradient(180deg, transparent 0%, ${devAccent.primary}22 45%, rgba(0,240,255,0.48) 88%, #00F0FF 100%)`,
                          }}
                        />

                        {/* ~380ms Full-Overlay BOOST Impact Burst: diagonal speed lines + razor neon slash */}
                        {isBursting && (
                          <div
                            key={`boost-burst-${dev.deviceKey}-${devBurstSeq}`}
                            className="absolute inset-0 overflow-hidden"
                          >
                            <svg
                              viewBox="0 0 360 720"
                              preserveAspectRatio="none"
                              className="anim-boost-speedlines absolute -inset-12 w-[calc(100%+96px)] h-[calc(100%+96px)]"
                            >
                              {[
                                { x: -20, y: 80, len: 220, w: 3.5, c: '#00F0FF', o: 0.9 },
                                { x: 40, y: 150, len: 280, w: 1.8, c: '#FFFFFF', o: 0.85 },
                                { x: 10, y: 230, len: 240, w: 3, c: devAccent.primary, o: 0.9 },
                                { x: 70, y: 310, len: 300, w: 2, c: '#22FF88', o: 0.85 },
                                { x: -10, y: 390, len: 260, w: 4, c: '#00F0FF', o: 0.92 },
                                { x: 60, y: 470, len: 250, w: 1.8, c: '#8B5CF6', o: 0.85 },
                                { x: 20, y: 550, len: 290, w: 3, c: '#FFFFFF', o: 0.88 },
                                { x: 80, y: 630, len: 230, w: 2.2, c: '#22FF88', o: 0.85 },
                              ].map((ln, idx) => (
                                <line
                                  key={idx}
                                  x1={ln.x}
                                  y1={ln.y}
                                  x2={ln.x + ln.len}
                                  y2={ln.y - ln.len * 0.34}
                                  stroke={ln.c}
                                  strokeOpacity={ln.o}
                                  strokeWidth={ln.w}
                                  strokeLinecap="round"
                                />
                              ))}
                            </svg>
                            <div
                              className="anim-boost-slash absolute left-0 right-0 top-[38%] h-14 -mx-16"
                              style={{
                                background:
                                  'linear-gradient(90deg, transparent 0%, rgba(0,240,255,0.45) 28%, rgba(255,255,255,0.96) 50%, rgba(34,255,136,0.58) 72%, transparent 100%)',
                                filter: 'blur(0.6px)',
                              }}
                            />
                            <div
                              className="anim-boost-slash absolute left-0 right-0 top-[46%] h-2 -mx-16"
                              style={{
                                background:
                                  'linear-gradient(90deg, transparent 0%, rgba(139,92,246,0.8) 45%, rgba(0,240,255,0.92) 70%, transparent 100%)',
                              }}
                            />
                          </div>
                        )}
                      </div>
                    )}

                    {/* Phase 4 (0–900ms): Center/Top impact callout with 1.15 -> 1.0 scale punch */}
                    {isBannerShowing && (
                      <div
                        key={`boost-banner-${dev.deviceKey}-${devBurstSeq}`}
                        aria-live="polite"
                        className="anim-callout-lock pointer-events-none absolute top-[62px] inset-x-3 z-30 flex items-center justify-center gap-2 py-2 px-3 rounded-lg border"
                        style={{
                          background: `linear-gradient(90deg, rgba(4,26,36,0.96) 0%, rgba(0,240,255,0.38) 48%, ${devAccent.primary}55 72%, rgba(4,26,36,0.96) 100%)`,
                          borderColor: 'rgba(255,255,255,0.78)',
                          boxShadow: `0 0 30px ${devAccent.primary}77`,
                        }}
                      >
                        <span className="w-2 h-2 rounded-full bg-[#22FF88]" />
                        <span className="text-[11px] font-extrabold tracking-[0.16em] text-white whitespace-nowrap">
                          {calloutText}
                        </span>
                      </div>
                    )}

                    {/* Top Bar */}
                    <div className="relative z-10 px-4 pt-4 pb-2.5 flex items-center justify-between gap-2 shrink-0">
                      <button
                        type="button"
                        aria-label="Back to devices"
                        onClick={() => setSelectedDetailKey(null)}
                        className="w-9 h-9 border flex items-center justify-center cursor-pointer"
                        style={{
                          backgroundColor: cardBg,
                          borderColor: isGame ? 'rgba(0,240,255,0.38)' : tk.border,
                          borderRadius: isGame ? '8px' : '12px',
                          color: inkMain,
                        }}
                      >
                        <ArrowLeft className="w-4 h-4" />
                      </button>

                      <div className="min-w-0 text-center flex-1">
                        <div
                          className="text-[9px] font-bold tracking-[0.14em]"
                          style={{ color: accentMain }}
                        >
                          {isGame ? 'TACTICAL ANIME HUD' : 'DEVICE DETAILS'}
                        </div>
                        <div className="text-[13px] font-semibold truncate">{dev.displayName}</div>
                      </div>

                      <span
                        className="px-2 py-1 text-[9px] font-bold tracking-wider shrink-0"
                        style={{
                          backgroundColor: isGame
                            ? hudRunning
                              ? 'rgba(34,255,136,0.16)'
                              : 'rgba(245,158,11,0.18)'
                            : subBg,
                          color: isGame
                            ? hudRunning
                              ? '#22FF88'
                              : '#FBBF24'
                            : isActiveOut && serviceRunning
                              ? devAccent.primary
                              : inkSub,
                          borderRadius: isGame ? '6px' : '10px',
                        }}
                      >
                        {isGame
                          ? hudRunning
                            ? 'HUD ACTIVE'
                            : 'HUD PAUSED'
                          : isActiveOut && serviceRunning
                            ? 'ACTIVE'
                            : isConn
                              ? 'STANDBY'
                              : 'IDLE'}
                      </span>
                    </div>

                    {/* Scrollable Details Content */}
                    <div className="relative z-10 flex-1 overflow-y-auto px-4 pb-5 space-y-3">
                      {/* Persistent Floating Hero Card with Boot Slash Surge, Reverse Collapse, Rotating Reticle & Snapping Corner Brackets */}
                      <div
                        key={`hero-${dev.deviceKey}-${isBursting ? devBurstSeq : isCollapsing ? 'collapse' : 'idle'}`}
                        className={`relative p-5 border flex flex-col items-center text-center space-y-2.5 overflow-hidden ${isBursting ? 'anim-boost-punch' : isCollapsing ? 'anim-hero-collapse' : !isGame || hudRunning ? 'anim-detail-float' : ''}`}
                        style={{
                          backgroundColor: cardBg,
                          borderRadius: isGame ? '10px' : '24px',
                          borderColor: isBursting
                            ? '#FFFFFF'
                            : isGame
                              ? `${devAccent.primary}99`
                              : `${devAccent.primary}55`,
                          borderWidth: isBursting ? '2px' : isGame ? '1.5px' : '1px',
                          boxShadow: isGame
                            ? `0 0 26px ${devAccent.primary}26, inset 0 0 20px rgba(0,240,255,0.08)`
                            : 'none',
                        }}
                      >
                        {/* Phase 2 (150–420ms): 4 Corner HUD Brackets snap inward from outside (or expand outward on OFF) */}
                        {(isGame || isCollapsing) && (
                          <div
                            key={`brackets-${dev.deviceKey}-${isCollapsing ? 'off' : devBurstSeq}`}
                            className={`pointer-events-none absolute inset-0 ${isCollapsing ? 'anim-bracket-collapse' : ''}`}
                          >
                            <span
                              className={`pointer-events-none absolute top-2 left-2 w-4 h-4 border-t-2 border-l-2 ${isBursting ? 'anim-bracket-snap-tl' : ''}`}
                              style={{ borderColor: '#00F0FF' }}
                            />
                            <span
                              className={`pointer-events-none absolute top-2 right-2 w-4 h-4 border-t-2 border-r-2 ${isBursting ? 'anim-bracket-snap-tr' : ''}`}
                              style={{ borderColor: devAccent.primary }}
                            />
                            <span
                              className={`pointer-events-none absolute bottom-2 left-2 w-4 h-4 border-b-2 border-l-2 ${isBursting ? 'anim-bracket-snap-bl' : ''}`}
                              style={{ borderColor: devAccent.primary }}
                            />
                            <span
                              className={`pointer-events-none absolute bottom-2 right-2 w-4 h-4 border-b-2 border-r-2 ${isBursting ? 'anim-bracket-snap-br' : ''}`}
                              style={{ borderColor: '#22FF88' }}
                            />
                          </div>
                        )}

                        <div className="inline-flex items-center gap-1.5">
                          <span
                            className="w-2 h-2 rounded-full"
                            style={{
                              backgroundColor: isGame
                                ? hudRunning
                                  ? '#22FF88'
                                  : '#FBBF24'
                                : isActiveOut && serviceRunning
                                  ? devAccent.primary
                                  : inkSub,
                            }}
                          />
                          <span
                            className="text-[10px] font-semibold tracking-wider"
                            style={{
                              color: isGame ? '#00F0FF' : isActiveOut && serviceRunning ? devAccent.primary : inkSub,
                            }}
                          >
                            {isGame
                              ? !serviceRunning
                                ? 'MONITOR PAUSED · HUD IDLE'
                                : isActiveOut
                                  ? 'GAMING ACTIVE · LIVE'
                                  : 'LOW-LATENCY TAG READY'
                              : isActiveOut && serviceRunning
                                ? 'Active Output'
                                : isConn
                                  ? 'Connected · Standby'
                                  : 'Not connected'}
                          </span>
                        </div>

                        {/* Settled Locked BOOST ENGAGED Badge while Game Mode is ON */}
                        {isGame && (
                          <div
                            key={`boost-badge-${dev.deviceKey}-${devBurstSeq}`}
                            className="anim-boost-badge inline-flex items-center gap-1.5 px-2.5 py-1 rounded-[6px] border text-[9px] font-extrabold tracking-[0.12em]"
                            style={{
                              backgroundColor: isBursting ? 'rgba(0,240,255,0.28)' : 'rgba(10,36,48,0.92)',
                              borderColor: isBursting ? '#FFFFFF' : 'rgba(0,240,255,0.62)',
                              color: isBursting ? '#FFFFFF' : '#22FF88',
                            }}
                          >
                            <span
                              className="w-1.5 h-1.5 rounded-full"
                              style={{ backgroundColor: isBursting ? '#FFFFFF' : '#22FF88' }}
                            />
                            BOOST ENGAGED
                          </div>
                        )}

                        <div className="relative flex items-center justify-center w-32 h-32">
                          {/* Phase 3 (200–650ms): Two expanding shockwave pulse rings behind artwork tinted to device accent */}
                          {isBursting && (
                            <div
                              key={`shock-${dev.deviceKey}-${devBurstSeq}`}
                              aria-hidden="true"
                              className="pointer-events-none absolute inset-0 flex items-center justify-center"
                            >
                              <span
                                className="anim-shockwave-1 absolute w-24 h-24 rounded-full border-[3px]"
                                style={{ borderColor: devAccent.primary }}
                              />
                              <span
                                className="anim-shockwave-2 absolute w-24 h-24 rounded-full border-[2.5px]"
                                style={{ borderColor: '#00F0FF' }}
                              />
                            </div>
                          )}
                          {(isGame || isCollapsing) && (
                            <svg
                              key={`reticle-${dev.deviceKey}-${isCollapsing ? 'off' : devBurstSeq}`}
                              aria-hidden="true"
                              viewBox="0 0 128 128"
                              className={`pointer-events-none absolute inset-0 w-full h-full ${isBursting ? 'anim-reticle-boot' : isCollapsing ? 'anim-reticle-collapse' : ''}`}
                            >
                              <circle
                                cx="64"
                                cy="64"
                                r="58"
                                fill="none"
                                stroke={devAccent.primary}
                                strokeOpacity="0.68"
                                strokeWidth="1.8"
                                strokeDasharray="18 10 6 10"
                                strokeLinecap="round"
                                className={`anim-hud-reticle ${!hudRunning ? 'anim-paused' : ''}`}
                              />
                              <circle
                                cx="64"
                                cy="64"
                                r="49"
                                fill="none"
                                stroke="#00F0FF"
                                strokeOpacity="0.55"
                                strokeWidth="1.3"
                                strokeDasharray="10 14"
                                strokeLinecap="round"
                                className={`anim-hud-reticle-rev ${!hudRunning ? 'anim-paused' : ''}`}
                              />
                            </svg>
                          )}
                          <DeviceArtwork
                            device={dev}
                            active={isConn || isGame}
                            isDark={isGame || themeMode !== 'day'}
                            sizeClass="w-24 h-24"
                          />
                        </div>

                        <div className="space-y-0.5">
                          <div className="text-[17px] font-bold leading-tight">{dev.displayName}</div>
                          <div className="text-[11px]" style={{ color: inkSub }}>
                            {dev.subtitle}
                          </div>
                        </div>

                        <div className="flex items-center gap-2 flex-wrap justify-center pt-1 tabular-nums">
                          <span
                            className="px-2.5 py-1.5 inline-flex items-center"
                            style={{ backgroundColor: subBg, borderRadius: isGame ? '6px' : '10px' }}
                          >
                            <AnimatedBatteryIndicator
                              batteryPct={effBattery}
                              isWired={isWired}
                              isActive={isConn && serviceRunning}
                              gameMode={isGame}
                              isDark={themeMode !== 'day'}
                            />
                          </span>
                          <span
                            className="px-2.5 py-1.5 text-[10px] font-semibold"
                            style={{
                              backgroundColor: subBg,
                              color: isGame ? '#E2F8FF' : inkMain,
                              borderRadius: isGame ? '6px' : '10px',
                            }}
                          >
                            Volume {volumePct}%
                          </span>
                        </div>
                      </div>

                      {/* Game Mode Switch Card */}
                      <div
                        className="p-4 border space-y-2.5"
                        style={{
                          backgroundColor: cardBg,
                          borderRadius: radius,
                          borderColor: isGame ? 'rgba(139,92,246,0.85)' : tk.border,
                          borderWidth: isGame ? '1.4px' : '1px',
                        }}
                      >
                        <div className="flex items-center justify-between gap-3">
                          <div className="flex items-center gap-2.5 min-w-0">
                            <span
                              className="w-9 h-9 flex items-center justify-center shrink-0"
                              style={{
                                backgroundColor: isGame ? 'rgba(0,240,255,0.14)' : subBg,
                                borderRadius: isGame ? '8px' : '12px',
                                color: accentMain,
                              }}
                            >
                              <Gamepad2 className="w-4 h-4" />
                            </span>
                            <div className="min-w-0">
                              <div className="text-[13px] font-bold">Game Mode</div>
                              <div
                                className="text-[10px] leading-snug"
                                style={{ color: isGame ? (hudRunning ? '#22FF88' : '#FBBF24') : inkSub }}
                              >
                                {isGame
                                  ? hudRunning
                                    ? 'GAMING ACTIVE · Tagged in Game tab'
                                    : 'HUD PAUSED · Resume monitoring to animate'
                                  : 'Switch to tactical anime HUD'}
                              </div>
                            </div>
                          </div>

                          <button
                            type="button"
                            role="switch"
                            aria-checked={isGame}
                            aria-label="Toggle Game Mode"
                            onClick={() => toggleGameMode(dev, !isGame)}
                            className="relative w-11 h-6 rounded-full transition-colors cursor-pointer shrink-0"
                            style={{
                              backgroundColor: isGame ? '#00F0FF' : tk.border,
                            }}
                          >
                            <span
                              className="absolute top-0.5 w-5 h-5 rounded-full transition-transform"
                              style={{
                                backgroundColor: isGame ? '#041016' : '#FFFFFF',
                                left: '2px',
                                transform: isGame ? 'translateX(20px)' : 'translateX(0)',
                              }}
                            />
                          </button>
                        </div>

                        {isGame && (
                          <div className="flex items-center gap-1.5 flex-wrap">
                            <span
                              className="px-2 py-0.5 rounded-[5px] text-[9px] font-bold tracking-wider"
                              style={{ backgroundColor: 'rgba(0,240,255,0.14)', color: '#00F0FF' }}
                            >
                              LOW-LATENCY TAG
                            </span>
                            <span
                              className="px-2 py-0.5 rounded-[5px] text-[9px] font-bold tracking-wider"
                              style={{ backgroundColor: 'rgba(139,92,246,0.18)', color: '#C4B5FD' }}
                            >
                              LOGGED IN GAME TAB
                            </span>
                          </div>
                        )}

                        <button
                          type="button"
                          onClick={() =>
                            showSnackbar('Opened phone sound panel (safe fallback — zero forced EQ bands).')
                          }
                          className="w-full h-9 border text-[11px] font-semibold inline-flex items-center justify-center gap-1.5 cursor-pointer"
                          style={{
                            borderRadius: isGame ? '8px' : '12px',
                            borderColor: isGame ? 'rgba(0,240,255,0.58)' : tk.border,
                            color: isGame ? '#00F0FF' : inkMain,
                            backgroundColor: 'transparent',
                          }}
                        >
                          <SlidersHorizontal className="w-3.5 h-3.5" />
                          Open Sound Panel
                        </button>
                      </div>

                      {/* 4 Sub-Header Sectioned Stats Card */}
                      <div
                        className="p-4 border space-y-2.5 text-[12px] tabular-nums"
                        style={{
                          backgroundColor: cardBg,
                          borderRadius: radius,
                          borderColor: isGame ? 'rgba(0,240,255,0.28)' : tk.border,
                        }}
                      >
                        {renderSubHeader('Live / Current Status')}
                        <div className="flex justify-between">
                          <span style={{ color: inkSub }}>Connected Timer</span>
                          <span className="font-semibold">
                            {isConn ? formatDuration(liveConnDur) : NOT_CONNECTED_LABEL}
                          </span>
                        </div>
                        <div className="flex justify-between">
                          <span style={{ color: inkSub }}>Active Output Timer</span>
                          <span
                            className="font-semibold"
                            style={{ color: isActivelyPlaying ? (isGame ? '#22FF88' : devAccent.primary) : inkMain }}
                          >
                            {isActivelyPlaying
                              ? formatDuration(liveActiveDur)
                              : isActiveOut && serviceRunning && !isPlaybackActive
                                ? `${formatDuration(liveActiveDur)} (paused)`
                                : isConn
                                  ? 'Standby'
                                  : NOT_CONNECTED_LABEL}
                          </span>
                        </div>
                        <div className="flex justify-between">
                          <span style={{ color: inkSub }}>Playback State</span>
                          <span className="font-semibold">
                            {!isConn
                              ? NOT_CONNECTED_LABEL
                              : !serviceRunning
                                ? 'Monitor paused'
                                : !isPlaybackActive
                                  ? 'Paused (no playback)'
                                  : isActiveOut
                                    ? 'Verified playing'
                                    : 'Standby'}
                          </span>
                        </div>
                        <div className="flex justify-between">
                          <span style={{ color: inkSub }}>Battery</span>
                          <span className="font-semibold">{formatBatteryLabel(effBattery, isWired)}</span>
                        </div>
                        <div className="flex justify-between gap-2">
                          <span style={{ color: inkSub }}>Signal Telemetry</span>
                          <span className="font-semibold truncate">{signalTelemetry}</span>
                        </div>

                        {renderSubHeader('Totals')}
                        <div className="flex justify-between">
                          <span style={{ color: inkSub }}>Total Connected</span>
                          <span className="font-semibold">{formatDuration(totalConnectedMs)}</span>
                        </div>
                        <div className="flex justify-between">
                          <span style={{ color: inkSub }}>Total Active Output</span>
                          <span className="font-semibold" style={{ color: accentMain }}>
                            {formatDuration(totalActiveMs)}
                          </span>
                        </div>

                        {renderSubHeader('Single-Session Metrics')}
                        <div className="flex justify-between">
                          <span style={{ color: inkSub }}>First Session</span>
                          <span className="font-semibold">{formatDuration(agg.firstSessionMs)}</span>
                        </div>
                        <div className="flex justify-between">
                          <span style={{ color: inkSub }}>Connects</span>
                          <span className="font-semibold">{agg.connects}</span>
                        </div>
                        <div className="flex justify-between">
                          <span style={{ color: inkSub }}>Drops</span>
                          <span className="font-semibold">{agg.drops}</span>
                        </div>
                        <div className="flex justify-between">
                          <span style={{ color: inkSub }}>Sessions</span>
                          <span className="font-semibold">{agg.sessionCount}</span>
                        </div>

                        {renderSubHeader('Windowed Totals')}
                        <div className="flex justify-between">
                          <span style={{ color: inkSub }}>Last 24h</span>
                          <span className="font-semibold" style={{ color: accentMain }}>
                            {formatDuration(agg.last24hMs)}
                          </span>
                        </div>
                        <div className="flex justify-between">
                          <span style={{ color: inkSub }}>Total (48h log)</span>
                          <span className="font-semibold">{formatDuration(totalActiveMs)}</span>
                        </div>
                      </div>

                      <button
                        type="button"
                        onClick={() => setSelectedDetailKey(null)}
                        className="w-full h-11 text-[12px] font-bold cursor-pointer"
                        style={{
                          borderRadius: isGame ? '8px' : '14px',
                          backgroundColor: accentMain,
                          color: isGame ? '#041016' : devAccent.onPrimary,
                        }}
                      >
                        {isGame ? 'DONE' : 'Done'}
                      </button>
                    </div>
                  </div>
                );
              })()}

              {/* Compact Bottom Half-Card Flash Pop-Up with Device-Tinted Glow, Badge, Border & Done Button */}
              {popup && (() => {
                const isDarkPop = themeMode !== 'day';
                const cardBg = isDarkPop ? '#0B0B0D' : '#FFFFFF';
                const baseDivider = isDarkPop ? '#2A2A30' : '#E5E5EA';
                const inkPrimary = isDarkPop ? '#FFFFFF' : '#000000';
                const inkSecondary = isDarkPop ? '#B8B8C2' : '#52525B';
                const subtleBg = isDarkPop ? '#1A1A1F' : '#F2F2F5';
                const popAccent = getDeviceAccent(popup.isUnknown ? KEY_UNKNOWN : popup.device.deviceKey, isDarkPop);
                const borderCol = popup.isUnknown ? baseDivider : `${popAccent.primary}70`;
                const solidBadge = popup.isUnknown || popup.isConnected;
                return (
                  <div
                    key={popup.id}
                    onClick={dismissPopup}
                    className="anim-backdrop-in absolute inset-0 z-50 bg-black/45 flex flex-col justify-end text-center"
                  >
                    <div
                      onClick={(e) => e.stopPropagation()}
                      className="anim-sheet-in relative z-10 w-full rounded-t-[28px] px-6 pt-3 pb-5 border-t border-x shadow-2xl flex flex-col items-center space-y-2.5"
                      style={{
                        backgroundColor: cardBg,
                        borderColor: borderCol,
                      }}
                    >
                      <div className="w-9 h-1 rounded-full" style={{ backgroundColor: baseDivider }} />

                      <span
                        className="px-3 py-1 rounded-[10px] text-[11px] font-semibold"
                        style={{
                          backgroundColor: solidBadge ? popAccent.primary : popAccent.softBg,
                          color: solidBadge ? popAccent.onPrimary : popAccent.primary,
                        }}
                      >
                        {popup.isUnknown ? 'Unknown Device' : popup.isConnected ? 'Connected' : 'Disconnected'}
                      </span>

                      <div className="space-y-0.5">
                        <div className="text-[18px] font-semibold leading-tight" style={{ color: inkPrimary }}>
                          {popup.isUnknown ? 'Srikn, this is not your device' : popup.device.displayName}
                        </div>
                        <div className="text-[11px]" style={{ color: inkSecondary }}>
                          {popup.isUnknown ? popup.device.displayName : popup.device.subtitle}
                        </div>
                      </div>

                      <div className="py-1 flex items-center justify-center">
                        <DeviceArtwork
                          device={popup.device}
                          active={popup.isConnected}
                          isDark={isDarkPop}
                          sizeClass="w-28 h-28"
                        />
                      </div>

                      <div className="w-full h-px" style={{ backgroundColor: baseDivider }} />

                      {popup.isConnected ? (
                        <div className="space-y-0.5 tabular-nums">
                          <div className="text-[12px] font-semibold" style={{ color: inkPrimary }}>
                            {formatBatteryLabel(popup.batteryPct, popup.device.connectionType === 'WIRED')} · Volume {popup.volumePct}%
                          </div>
                          <div className="text-[11px]" style={{ color: inkSecondary }}>
                            {formatSignalDetailed(
                              popup.lastRssiDbm,
                              popup.proximityTrend,
                              popup.device.connectionType === 'WIRED',
                            )}
                          </div>
                        </div>
                      ) : (
                        <div className="space-y-0.5 tabular-nums">
                          <div className="text-[12px] font-semibold" style={{ color: inkPrimary }}>
                            Session {formatDuration(popup.sessionDurationMs)} ·{' '}
                            {formatDropReasonLabel(popup.disconnectReasonProxy)}
                          </div>
                          <div className="text-[11px]" style={{ color: inkSecondary }}>
                            {popup.device.connectionType === 'WIRED'
                              ? WIRED_LABEL
                              : `Last signal: ${formatSignalLabel(popup.lastRssiDbm, false)}`}
                          </div>
                        </div>
                      )}

                      <div className="w-24 h-[3px] rounded-full overflow-hidden" style={{ backgroundColor: subtleBg }}>
                        <div
                          className="anim-dismiss-bar h-full w-full"
                          style={{
                            animationDuration: `${AUTO_DISMISS_MS}ms`,
                            backgroundColor: popAccent.primary,
                          }}
                        />
                      </div>

                      <button
                        type="button"
                        onClick={dismissPopup}
                        className="w-full h-11 rounded-[14px] text-[13px] font-semibold cursor-pointer transition-opacity hover:opacity-90"
                        style={{ backgroundColor: popAccent.primary, color: popAccent.onPrimary }}
                      >
                        Done
                      </button>
                    </div>
                  </div>
                );
              })()}

              {/* Auto-dismissing Snackbar Banner for Game Mode / Sound Panel / Output Switch Feedback */}
              {snackbarMsg && (
                <button
                  type="button"
                  onClick={() => setSnackbarMsg(null)}
                  className="anim-sheet-in absolute bottom-14 left-4 right-4 z-[60] rounded-xl px-3.5 py-2.5 text-left text-[11px] font-medium shadow-xl border cursor-pointer"
                  style={{
                    backgroundColor: '#0D121F',
                    borderColor: 'rgba(0, 240, 255, 0.65)',
                    color: '#E8FAFF',
                  }}
                >
                  {snackbarMsg}
                </button>
              )}
            </div>
          </div>
        </div>

        {/* RIGHT: Interactive Simulator & ZIP Explorer */}
        <div className="lg:col-span-7 space-y-4">
          <div className="flex items-center gap-1 p-1 bg-[#EBEEF2] rounded-lg overflow-x-auto">
            {(
              [
                ['events', 'Event Triggers'],
                ['matcher', 'Alias & Masked MAC'],
                ['tree', 'ZIP Contents'],
              ] as [InspectorTab, string][]
            ).map(([id, label]) => (
              <button
                key={id}
                type="button"
                onClick={() => setInspectorTab(id)}
                className={`px-3 py-1.5 text-xs font-medium rounded-md transition-colors whitespace-nowrap shrink-0 cursor-pointer ${
                  inspectorTab === id
                    ? 'bg-white text-[#0F172A] shadow-sm'
                    : 'text-[#475569] hover:text-[#0F172A]'
                }`}
              >
                {label}
              </button>
            ))}
          </div>

          {inspectorTab === 'events' && (
            <div className="rounded-xl bg-white border border-[#E2E8F0] p-5 space-y-5">
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <label className="block space-y-1.5">
                  <div className="flex items-center justify-between text-xs font-medium text-[#0F172A]">
                    <span>Battery %</span>
                    <button
                      type="button"
                      onClick={() => setBatteryAvailable((v) => !v)}
                      className="text-[11px] font-medium text-[#0F766E] cursor-pointer"
                    >
                      {batteryAvailable ? `${batteryValue}%` : 'Unavailable'}
                    </button>
                  </div>
                  <input
                    type="range"
                    min={5}
                    max={100}
                    value={batteryValue}
                    disabled={!batteryAvailable}
                    onChange={(e) => setBatteryValue(Number(e.target.value))}
                    className="w-full accent-[#0F766E] disabled:opacity-40"
                  />
                </label>

                <label className="block space-y-1.5">
                  <div className="flex items-center justify-between text-xs font-medium text-[#0F172A]">
                    <span>Media Volume</span>
                    <span className="text-[11px] tabular-nums text-[#0F766E]">{volumePct}%</span>
                  </div>
                  <input
                    type="range"
                    min={0}
                    max={100}
                    value={volumePct}
                    onChange={(e) => setVolumePct(Number(e.target.value))}
                    className="w-full accent-[#0F766E]"
                  />
                </label>

                <label className="block space-y-1.5">
                  <div className="flex items-center justify-between text-xs font-medium text-[#0F172A]">
                    <span>Bluetooth Signal (RSSI)</span>
                    <button
                      type="button"
                      onClick={() => setRssiAvailable((v) => !v)}
                      className="text-[11px] font-medium text-[#0F766E] cursor-pointer"
                    >
                      {rssiAvailable ? `${rssiValue} dBm` : 'Unavailable'}
                    </button>
                  </div>
                  <input
                    type="range"
                    min={-96}
                    max={-42}
                    value={rssiValue}
                    disabled={!rssiAvailable}
                    onChange={(e) => setRssiValue(Number(e.target.value))}
                    className="w-full accent-[#0F766E] disabled:opacity-40"
                  />
                </label>

                <label className="flex items-center gap-2 text-xs font-medium text-[#334155] pt-5 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={wiredHasMic}
                    onChange={(e) => setWiredHasMic(e.target.checked)}
                    className="rounded accent-[#0F766E]"
                  />
                  Makpower wired headset has inline mic
                </label>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
                <button
                  type="button"
                  onClick={() => simulateConnect(KEY_ZEB_THUNDER)}
                  className="h-10 px-3 rounded-lg bg-[#0F172A] text-white text-xs font-medium hover:bg-[#1E293B] cursor-pointer"
                >
                  Connect Zeb-Thunder
                </button>
                <button
                  type="button"
                  onClick={() => simulateDisconnect(KEY_ZEB_THUNDER, false)}
                  className="h-10 px-3 rounded-lg bg-[#EEF2F5] text-[#0F172A] text-xs font-medium hover:bg-[#E2E8F0] cursor-pointer"
                >
                  Disconnect Zeb-Thunder
                </button>

                <button
                  type="button"
                  onClick={() => simulateConnect(KEY_NORD_BUDS)}
                  className="h-10 px-3 rounded-lg bg-[#0F766E] text-white text-xs font-medium hover:bg-[#0D655E] cursor-pointer"
                >
                  Connect Nord Buds 3r (Masked MAC)
                </button>
                <button
                  type="button"
                  onClick={() => simulateDisconnect(KEY_NORD_BUDS, false)}
                  className="h-10 px-3 rounded-lg bg-[#EEF2F5] text-[#0F172A] text-xs font-medium hover:bg-[#E2E8F0] cursor-pointer"
                >
                  Disconnect Nord Buds 3r
                </button>

                <button
                  type="button"
                  onClick={() => simulateConnect(KEY_MAKPOWER)}
                  className="h-10 px-3 rounded-lg bg-[#334155] text-white text-xs font-medium hover:bg-[#1E293B] cursor-pointer"
                >
                  Plug in Makpower (Wired)
                </button>
                <button
                  type="button"
                  onClick={() => simulateDisconnect(KEY_MAKPOWER, true)}
                  className="h-10 px-3 rounded-lg bg-[#EEF2F5] text-[#0F172A] text-xs font-medium hover:bg-[#E2E8F0] cursor-pointer"
                >
                  Unplug Makpower
                </button>

                <button
                  type="button"
                  onClick={() => simulateConnect(KEY_UNKNOWN, 'JBL Tune 510BT', 'A4:77:33:90:1B:4E')}
                  className="h-10 px-3 rounded-lg bg-[#C2410C] text-white text-xs font-medium hover:bg-[#9A3412] cursor-pointer"
                >
                  Trigger Unknown Device Radar
                </button>
                <button
                  type="button"
                  onClick={() => simulateDisconnect(KEY_UNKNOWN, false)}
                  className="h-10 px-3 rounded-lg bg-[#FFF1F2] text-[#9F1239] border border-[#FECDD3] text-xs font-medium hover:bg-[#FFE4E6] cursor-pointer"
                >
                  Disconnect Unknown
                </button>
                <button
                  type="button"
                  onClick={handleTogglePlayback}
                  className="h-10 px-3 rounded-lg border text-xs font-medium cursor-pointer"
                  style={{
                    backgroundColor: isPlaybackActive ? '#ECFDF5' : '#FEF3C7',
                    borderColor: isPlaybackActive ? '#6EE7B7' : '#FCD34D',
                    color: isPlaybackActive ? '#065F46' : '#92400E',
                  }}
                >
                  Audio: {isPlaybackActive ? 'Playing (Active ticks)' : 'Paused (Active frozen)'}
                </button>
                <button
                  type="button"
                  onClick={simulateRssiSample}
                  className="h-10 px-3 rounded-lg border border-[#E2E8F0] text-[#0F172A] text-xs font-medium hover:bg-[#F8FAFC] cursor-pointer"
                >
                  Record RSSI Sample
                </button>
              </div>

              <div className="flex flex-wrap gap-2 pt-1 border-t border-[#E2E8F0]">
                <button
                  type="button"
                  onClick={simulateLongSessionBoost}
                  className="px-3 py-1.5 rounded-lg bg-[#0D121F] text-[#00F0FF] border border-[#00F0FF]/50 text-[11px] font-semibold hover:opacity-90 cursor-pointer"
                >
                  Simulate +2h 15m Continuous Session
                </button>
                <button
                  type="button"
                  onClick={() => {
                    const target = featuredDevice ?? knownDevices[0];
                    if (target) {
                      markInteraction();
                      setSelectedDetailKey(target.deviceKey);
                    }
                  }}
                  className="px-3 py-1.5 rounded-lg border border-[#E2E8F0] text-[11px] font-medium text-[#0F172A] hover:bg-[#F8FAFC] cursor-pointer"
                >
                  Open Device Details &amp; Game Mode
                </button>
                <button
                  type="button"
                  onClick={simulateOrphanRecovery}
                  className="px-3 py-1.5 rounded-lg border border-[#E2E8F0] text-[11px] font-medium text-[#334155] hover:bg-[#F8FAFC] cursor-pointer"
                >
                  Simulate Restart Checkpoint Recovery
                </button>
                <button
                  type="button"
                  onClick={() => setPermOverlay((v) => !v)}
                  className="px-3 py-1.5 rounded-lg border border-[#E2E8F0] text-[11px] font-medium text-[#334155] hover:bg-[#F8FAFC] cursor-pointer"
                >
                  {permOverlay ? 'Test Overlay-Off Fallback Notification' : 'Re-enable Overlay Pop-Ups'}
                </button>
              </div>

              {lifecycleNote && (
                <p className="text-xs font-medium text-[#0F766E]">{lifecycleNote}</p>
              )}
            </div>
          )}

          {inspectorTab === 'matcher' && (
            <div className="rounded-xl bg-white border border-[#E2E8F0] p-5 space-y-4">
              <div className="space-y-1">
                <h3 className="text-sm font-semibold text-[#0F172A]">
                  Alias-First &amp; Masked MAC Matcher
                </h3>
                <p className="text-xs text-[#475569]">
                  Matches &ldquo;Buds Pro 3&rdquo; / &ldquo;OnePlus Nord Buds 3r&rdquo; safely even when Android masks MAC IDs as <span className="font-mono">02:00:00:00:00:00</span>.
                </p>
              </div>
              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                <label className="block space-y-1 text-xs font-medium text-[#334155]">
                  <span>Bluetooth Name / Alias</span>
                  <input
                    type="text"
                    value={matcherName}
                    onChange={(e) => setMatcherName(e.target.value)}
                    className="w-full px-3 py-2 text-xs rounded-lg border border-[#E2E8F0] text-[#0F172A]"
                  />
                </label>
                <label className="block space-y-1 text-xs font-medium text-[#334155]">
                  <span>MAC Address (can be masked)</span>
                  <input
                    type="text"
                    value={matcherMac}
                    onChange={(e) => setMatcherMac(e.target.value)}
                    className="w-full px-3 py-2 text-xs font-mono rounded-lg border border-[#E2E8F0] text-[#0F172A]"
                  />
                </label>
              </div>
              <label className="flex items-center gap-2 text-xs text-[#334155] cursor-pointer">
                <input
                  type="checkbox"
                  checked={autoBindEnabled}
                  onChange={(e) => setAutoBindEnabled(e.target.checked)}
                  className="accent-[#0F766E]"
                />
                Auto-bind unmasked MAC address on match
              </label>
              <button
                type="button"
                onClick={handleRunMatcher}
                className="h-9 px-4 rounded-lg bg-[#0F172A] text-white text-xs font-medium hover:bg-[#1E293B] cursor-pointer"
              >
                Run Match &amp; Show Pop-Up
              </button>
              {lastMatch && (
                <div className="rounded-lg bg-[#F8FAFC] border border-[#E2E8F0] p-3 text-xs text-[#334155] space-y-1">
                  <div>
                    Result:{' '}
                    <strong className="text-[#0F172A]">
                      {lastMatch.isUnknown ? 'Srikn, this is not your device' : lastMatch.device.displayName}
                    </strong>
                  </div>
                  <div>
                    Matched by: <span className="font-mono">{lastMatch.matchedBy}</span> · Masked MAC:{' '}
                    <span className="font-mono">{String(lastMatch.macMaskedByAndroid)}</span>
                  </div>
                </div>
              )}
            </div>
          )}

          {inspectorTab === 'tree' && (
            <div className="rounded-xl bg-white border border-[#E2E8F0] max-h-[540px] overflow-y-auto divide-y divide-[#F1F5F9]">
              {groupedTree.map(([folder, items]) => {
                const open = expandedFolders[folder] ?? false;
                return (
                  <div key={folder}>
                    <button
                      type="button"
                      onClick={() =>
                        setExpandedFolders((prev) => ({ ...prev, [folder]: !open }))
                      }
                      className="w-full px-4 py-2.5 flex items-center gap-2 text-left hover:bg-[#F8FAFC] cursor-pointer"
                    >
                      <ChevronRight
                        className={`w-3.5 h-3.5 text-[#64748B] transition-transform ${
                          open ? 'rotate-90' : ''
                        }`}
                      />
                      <Folder className="w-3.5 h-3.5 text-[#0F766E]" />
                      <span className="text-xs font-mono text-[#0F172A] truncate">{folder}</span>
                      <span className="ml-auto text-[11px] text-[#64748B] tabular-nums">
                        {items.length}
                      </span>
                    </button>
                    {open && (
                      <div className="pb-1.5">
                        {items.map((entry) => {
                          const isPng = entry.name.endsWith('.png');
                          return (
                            <button
                              key={entry.path}
                              type="button"
                              disabled={!entry.selectablePath}
                              onClick={() => {
                                if (entry.selectablePath) onSelectSourceFile(entry.selectablePath);
                              }}
                              className="w-full pl-10 pr-4 py-1.5 flex items-center justify-between text-left hover:bg-[#F8FAFC] disabled:opacity-75 cursor-pointer"
                            >
                              <span className="inline-flex items-center gap-2 text-xs font-mono text-[#334155] truncate">
                                {isPng ? (
                                  <FileImage className="w-3.5 h-3.5 text-[#0F766E] shrink-0" />
                                ) : (
                                  <FileCode2 className="w-3.5 h-3.5 text-[#64748B] shrink-0" />
                                )}
                                {entry.name}
                              </span>
                              <span className="text-[11px] text-[#64748B] tabular-nums shrink-0">
                                {entry.meta}
                              </span>
                            </button>
                          );
                        })}
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
          )}
        </div>
      </div>
    </section>
  );
}
