<?php

namespace App\Http\Controllers\Admin;

use App\Http\Controllers\Controller;
use App\Models\CommunityReport;
use App\Models\User;
use Illuminate\Http\Request;

/**
 * Laporan chat komunitas.
 *
 * Admin melihat pesan yang dilaporkan beserta pelapornya, lalu memutuskan:
 * bisukan sementara (mute 1/7/30 hari), blokir permanen (ban), atau abaikan.
 */
class AdminCommunityController extends Controller
{
    public function index(Request $request)
    {
        $status = $request->query('status', 'open');

        $reports = CommunityReport::query()
            ->with(['message:id,body,user_id,created_at', 'reporter:id,name,email', 'reported:id,name,email,chat_banned,chat_muted_until'])
            ->when($status !== 'all', fn ($q) => $q->where('status', $status))
            ->latest()
            ->paginate(20)
            ->withQueryString();

        return view('admin.community.index', compact('reports', 'status'));
    }

    /** Bisukan pelaku selama beberapa hari. */
    public function mute(Request $request, CommunityReport $report)
    {
        $days = (int) $request->input('days', 7);
        $days = max(1, min($days, 365));

        $user = User::find($report->reported_id);
        if (! $user) {
            return back()->with('error', 'Akun pelaku sudah tidak ada, laporan tidak bisa ditindak.');
        }
        $user->update(['chat_muted_until' => now()->addDays($days)]);

        $report->update(['status' => 'handled', 'decided_at' => now()]);

        return back()->with('success', "{$user->name} dibisukan {$days} hari dari chat komunitas.");
    }

    /** Blokir permanen dari chat. */
    public function ban(CommunityReport $report)
    {
        $user = User::find($report->reported_id);
        if (! $user) {
            return back()->with('error', 'Akun pelaku sudah tidak ada, laporan tidak bisa ditindak.');
        }

        $user->update(['chat_banned' => true, 'chat_muted_until' => null]);

        $report->update(['status' => 'handled', 'decided_at' => now()]);

        return back()->with('success', "{$user->name} diblokir dari chat komunitas.");
    }

    /** Anggap laporan tidak melanggar. */
    public function dismiss(CommunityReport $report)
    {
        $report->update(['status' => 'dismissed', 'decided_at' => now()]);

        return back()->with('success', 'Laporan diabaikan.');
    }

    /** Cabut blokir/bisukan kalau admin berubah pikiran. */
    public function release(User $user)
    {
        $user->update(['chat_banned' => false, 'chat_muted_until' => null]);

        return back()->with('success', "{$user->name} bisa kembali menulis di chat.");
    }
}
