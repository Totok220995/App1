import { useState } from 'react';
import { Download, FolderGit2, Layers, CheckCircle2, Smartphone, Wifi, Bluetooth } from 'lucide-react';
import { CodeExplorer } from './components/CodeExplorer';
import { WtpPreview } from './components/WtpPreview';
import { PROJECT_FILES, downloadStandaloneZip } from './data/androidProject';

type TabId = 'panduan' | 'kode' | 'pratinjau';

export default function App() {
  const [tab, setTab] = useState<TabId>('panduan');
  const [downloading, setDownloading] = useState(false);

  const handleDownload = async () => {
    setDownloading(true);
    try {
      await downloadStandaloneZip();
    } finally {
      setDownloading(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#f4f7fb] text-[#0f2a4d]">
      {/* 3-zone Top Bar Contract */}
      <header className="sticky top-0 z-20 bg-white/95 backdrop-blur border-b border-slate-200">
        <div className="max-w-6xl mx-auto px-6 h-16 flex items-center justify-between gap-8">
          <button
            type="button"
            onClick={() => setTab('panduan')}
            className="text-base font-bold tracking-tight text-slate-900 whitespace-nowrap shrink-0"
          >
            WTP Monitor Android
          </button>

          <nav className="hidden md:flex items-center gap-6 text-sm font-medium text-slate-600">
            <button
              type="button"
              onClick={() => setTab('panduan')}
              className={`whitespace-nowrap shrink-0 transition-colors ${
                tab === 'panduan' ? 'text-blue-700 font-semibold' : 'hover:text-slate-900'
              }`}
            >
              Panduan GitHub
            </button>
            <button
              type="button"
              onClick={() => setTab('kode')}
              className={`whitespace-nowrap shrink-0 transition-colors ${
                tab === 'kode' ? 'text-blue-700 font-semibold' : 'hover:text-slate-900'
              }`}
            >
              Kode Native
            </button>
            <button
              type="button"
              onClick={() => setTab('pratinjau')}
              className={`whitespace-nowrap shrink-0 transition-colors ${
                tab === 'pratinjau' ? 'text-blue-700 font-semibold' : 'hover:text-slate-900'
              }`}
            >
              Pratinjau UI
            </button>
          </nav>

          <button
            type="button"
            onClick={handleDownload}
            disabled={downloading}
            className="inline-flex items-center gap-2 px-4 py-2 text-xs font-semibold text-white bg-[#1d63d6] rounded-lg hover:bg-blue-700 disabled:opacity-60 transition-colors whitespace-nowrap shrink-0"
          >
            <Download className="w-3.5 h-3.5" />
            {downloading ? 'Menyiapkan…' : 'Unduh ZIP Android'}
          </button>
        </div>
      </header>

      <main className="max-w-6xl mx-auto px-6 py-8">
        {/* Mobile Tab Switch */}
        <div className="md:hidden mb-6 inline-flex items-center gap-1 p-1 bg-slate-200/70 rounded-lg">
          {(
            [
              ['panduan', 'Panduan'],
              ['kode', 'Kode'],
              ['pratinjau', 'Pratinjau'],
            ] as Array<[TabId, string]>
          ).map(([id, label]) => (
            <button
              key={id}
              type="button"
              onClick={() => setTab(id)}
              className={`px-3.5 py-1.5 text-xs font-semibold rounded-md whitespace-nowrap ${
                tab === id ? 'bg-white text-blue-700 shadow-sm' : 'text-slate-600'
              }`}
            >
              {label}
            </button>
          ))}
        </div>

        {/* Hero Summary */}
        <section className="mb-8 pb-8 border-b border-slate-200">
          <div className="flex flex-col lg:flex-row lg:items-end lg:justify-between gap-6">
            <div className="max-w-2xl">
              <div className="text-xs font-medium text-slate-500">
                Kotlin · Jetpack Compose · Material 3 · Tanpa WebView
              </div>
              <h1 className="mt-2 text-3xl sm:text-4xl font-bold tracking-tight text-slate-900 text-balance">
                Proyek Android Native Siap Build APK di GitHub
              </h1>
              <p className="mt-3 text-sm sm:text-base text-slate-600 leading-relaxed">
                Seluruh fitur dari file HTML <strong>WTP Monitor</strong> sudah ditulis ulang
                menjadi kode aplikasi Android asli—lengkap dengan alur otomatis{' '}
                <strong>GitHub Actions</strong> untuk menghasilkan file <code>app-debug.apk</code>.
              </p>
            </div>
            <div className="grid grid-cols-3 gap-6 shrink-0 tabular-nums">
              <div>
                <div className="text-2xl font-bold text-slate-900">{PROJECT_FILES.length}</div>
                <div className="text-xs text-slate-500 mt-0.5">File proyek</div>
              </div>
              <div>
                <div className="text-2xl font-bold text-slate-900">14</div>
                <div className="text-xs text-slate-500 mt-0.5">Pompa dipantau</div>
              </div>
              <div>
                <div className="text-2xl font-bold text-slate-900">API 26+</div>
                <div className="text-xs text-slate-500 mt-0.5">Android 8.0–14</div>
              </div>
            </div>
          </div>
        </section>

        {tab === 'panduan' && (
          <div className="space-y-8">
            {/* 3-step GitHub Build Guide */}
            <section>
              <h2 className="text-lg font-bold text-slate-900 mb-4">
                3 langkah menghasilkan file APK di GitHub
              </h2>
              <div className="grid grid-cols-1 md:grid-cols-3 gap-5">
                <div className="bg-white border border-slate-200 rounded-xl p-5">
                  <div className="text-xs font-semibold text-blue-700 mb-2">Langkah 1</div>
                  <h3 className="text-sm font-bold text-slate-900">Push ke repositori GitHub</h3>
                  <p className="text-xs text-slate-600 leading-relaxed mt-2">
                    Gunakan tombol GitHub di AI Studio (langsung menyertakan folder{' '}
                    <code className="font-mono-code">android-app/</code> dan{' '}
                    <code className="font-mono-code">.github/workflows/build-apk.yml</code>), atau
                    klik <strong>Unduh ZIP Android</strong> lalu unggah isinya ke repositori baru.
                  </p>
                </div>
                <div className="bg-white border border-slate-200 rounded-xl p-5">
                  <div className="text-xs font-semibold text-blue-700 mb-2">Langkah 2</div>
                  <h3 className="text-sm font-bold text-slate-900">Tunggu GitHub Actions selesai</h3>
                  <p className="text-xs text-slate-600 leading-relaxed mt-2">
                    Buka tab <strong>Actions</strong> di repositori GitHub kamu. Workflow{' '}
                    <strong>Build WTP Monitor APK</strong> otomatis mengunduh JDK 17, Android SDK,
                    dan Gradle 8.7 lalu meng-compile proyek Kotlin.
                  </p>
                </div>
                <div className="bg-white border border-slate-200 rounded-xl p-5">
                  <div className="text-xs font-semibold text-blue-700 mb-2">Langkah 3</div>
                  <h3 className="text-sm font-bold text-slate-900">Unduh & pasang file APK</h3>
                  <p className="text-xs text-slate-600 leading-relaxed mt-2">
                    Setelah status centang hijau, buka run tersebut dan unduh artifact{' '}
                    <code className="font-mono-code">WTP-Monitor-debug-apk</code>. Ekstrak file ZIP
                    dan install <code className="font-mono-code">app-debug.apk</code> di HP Android.
                  </p>
                </div>
              </div>
            </section>

            {/* Native Architecture Highlights */}
            <section>
              <h2 className="text-lg font-bold text-slate-900 mb-4">
                Apa saja yang sudah ditulis ulang secara native
              </h2>
              <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
                <FeatureItem
                  icon={Layers}
                  title="Skema 2D Canvas Asli"
                  desc="Area WWT dan Utility digambar langsung menggunakan Compose Canvas dengan animasi aliran pipa, kipas pompa berputar, LED sumur, dan deteksi ketuk."
                />
                <FeatureItem
                  icon={Smartphone}
                  title="Engine 3D OpenGL ES 3.0 Native"
                  desc="Grafis 3D real-time kualitas game tanpa WebView/HTML: 4× MSAA, HDR Bloom + ACES, shader PBR + normal map 1024px, shadow lembut 3072px Poisson PCF, pabrik Indofood & gedung detail tinggi, uap cerobong, sorot lampu truk, dan pemilih kualitas grafis."
                />
                <FeatureItem
                  icon={Wifi}
                  title="Polling WiFi ESP32 Lokal"
                  desc="Membaca http://IP-ESP32/data setiap detik via HttpURLConnection dengan dukungan HTTP cleartext LAN, plus fitur tes koneksi WWT & Utility."
                />
                <FeatureItem
                  icon={Bluetooth}
                  title="Bluetooth Klasik (SPP)"
                  desc="Koneksi RFCOMM asli ke hingga 2 ESP32 sekaligus untuk membaca data serial pompa, cek IP, dan mengirim perintah ganti SSID/password WiFi."
                />
                <FeatureItem
                  icon={CheckCircle2}
                  title="Riwayat Alarm & Pengaturan"
                  desc="Mencatat setiap kejadian TRIP dan Kembali AMAN (hingga 200 entri) serta menyimpan pengaturan secara permanen di SharedPreferences."
                />
                <FeatureItem
                  icon={FolderGit2}
                  title="Jadwal Shift Operator"
                  desc="Rotasi 8 hari (2 Pagi, 2 Siang, 2 Malam, 2 Libur) untuk kru Utility dan WWT, lengkap dengan hitung mundur pergantian shift dan uji simulasi."
                />
              </div>
            </section>

            <div className="bg-white border border-slate-200 rounded-xl p-5 flex flex-col sm:flex-row sm:items-center sm:justify-between gap-4">
              <div>
                <h3 className="text-sm font-bold text-slate-900">Ingin memeriksa kode sumbernya?</h3>
                <p className="text-xs text-slate-600 mt-1">
                  Semua file Kotlin, Gradle, manifest, ikon adaptif, dan workflow GitHub Actions
                  tersedia untuk dilihat atau disalin langsung.
                </p>
              </div>
              <div className="flex items-center gap-3 shrink-0">
                <button
                  type="button"
                  onClick={() => setTab('kode')}
                  className="px-4 py-2 text-xs font-semibold text-slate-700 border border-slate-200 rounded-lg hover:bg-slate-50 transition-colors whitespace-nowrap"
                >
                  Buka Kode Native
                </button>
                <button
                  type="button"
                  onClick={() => setTab('pratinjau')}
                  className="px-4 py-2 text-xs font-semibold text-blue-700 bg-blue-50 rounded-lg hover:bg-blue-100 transition-colors whitespace-nowrap"
                >
                  Lihat Pratinjau UI
                </button>
              </div>
            </div>
          </div>
        )}

        {tab === 'kode' && <CodeExplorer />}

        {tab === 'pratinjau' && <WtpPreview />}
      </main>
    </div>
  );
}

function FeatureItem({
  icon: Icon,
  title,
  desc,
}: {
  icon: typeof Layers;
  title: string;
  desc: string;
}) {
  return (
    <div className="bg-white border border-slate-200 rounded-xl p-5">
      <Icon className="w-5 h-5 text-[#1d63d6] mb-3" />
      <h3 className="text-sm font-bold text-slate-900">{title}</h3>
      <p className="text-xs text-slate-600 leading-relaxed mt-1.5">{desc}</p>
    </div>
  );
}
