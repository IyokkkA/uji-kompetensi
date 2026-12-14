@extends('layouts.admin')

@section('title', 'Laporan Komunitas')

@section('content')
<div class="max-w-5xl mx-auto">
  <div class="flex flex-wrap items-center gap-2 mb-5">
    @foreach (['open' => 'Baru', 'handled' => 'Ditindak', 'dismissed' => 'Diabaikan', 'all' => 'Semua'] as $key => $label)
      <a href="{{ route('admin.community.index', ['status' => $key]) }}"
         class="px-3 py-1.5 rounded-lg text-xs font-semibold {{ $status === $key ? 'bg-green-600 text-white' : 'bg-slate-100 text-slate-600' }}">
        {{ $label }}
      </a>
    @endforeach
  </div>


  <div class="space-y-3">
    @forelse ($reports as $report)
      <div class="bg-white rounded-2xl border border-slate-100 p-4">
        <div class="flex flex-wrap items-start gap-3">
          <div class="flex-1 min-w-[260px]">
            <p class="text-xs uppercase tracking-wide text-slate-400 mb-1">
              {{ $report->reason }} · dilaporkan {{ $report->created_at?->format('d M Y H:i') }}
            </p>
            <p class="text-sm text-slate-800 bg-slate-50 border border-slate-100 rounded-xl px-3 py-2">
              “{{ $report->message->body ?? '(pesan sudah tidak ada)' }}”
            </p>
            <p class="text-xs text-slate-500 mt-2">
              Pelaku: <span class="font-semibold text-slate-700">{{ $report->reported->name ?? '—' }}</span>
              ({{ $report->reported->email ?? '' }})
              @if ($report->reported?->chat_banned)
                · <span class="text-rose-600 font-semibold">DIBLOKIR</span>
              @elseif ($report->reported?->chat_muted_until?->isFuture())
                · <span class="text-amber-600 font-semibold">dibisukan s.d. {{ $report->reported->chat_muted_until->format('d M Y H:i') }}</span>
              @endif
            </p>
            <p class="text-xs text-slate-400">Pelapor: {{ $report->reporter->name ?? '—' }} · status {{ $report->status }}</p>
            @if ($report->note)
              <p class="text-xs text-slate-500 mt-1">Catatan pelapor: {{ $report->note }}</p>
            @endif
          </div>

          <div class="flex flex-col gap-2 w-48">
            @if ($report->status === 'open')
              @foreach ([1, 7, 30] as $days)
                <form method="POST" action="{{ route('admin.community.mute', $report) }}">
                  @csrf
                  <input type="hidden" name="days" value="{{ $days }}">
                  <button class="w-full px-3 py-1.5 rounded-lg bg-amber-50 text-amber-700 text-xs font-semibold">
                    Bisukan {{ $days }} hari
                  </button>
                </form>
              @endforeach
              <form method="POST" action="{{ route('admin.community.ban', $report) }}" onsubmit=\"return confirm('Blokir pengguna ini dari chat komunitas secara permanen?')\">
                @csrf
                <button class="w-full px-3 py-1.5 rounded-lg bg-rose-600 text-white text-xs font-semibold">Blokir dari chat</button>
              </form>
              <form method="POST" action="{{ route('admin.community.dismiss', $report) }}">
                @csrf
                <button class="w-full px-3 py-1.5 rounded-lg bg-slate-100 text-slate-600 text-xs font-semibold">Abaikan</button>
              </form>
            @else
              <span class="text-xs text-slate-400 text-center">{{ $report->decided_at?->format('d M Y') }}</span>
            @endif

            @if ($report->reported)
              <form method="POST" action="{{ route('admin.community.release', $report->reported) }}">
                @csrf
                <button class="w-full px-3 py-1.5 rounded-lg bg-slate-50 border border-slate-200 text-slate-600 text-xs font-semibold">
                  Cabut blokir/bisukan
                </button>
              </form>
            @endif
          </div>
        </div>
      </div>
    @empty
      <div class="bg-white rounded-2xl border border-slate-100 p-8 text-center text-slate-400">
        Belum ada laporan.
      </div>
    @endforelse
  </div>

  <div class="mt-4">{{ $reports->onEachSide(1)->links() }}</div>
</div>
@endsection
