<?php

namespace App\Models;

use Illuminate\Database\Eloquent\Model;
use Illuminate\Database\Eloquent\Relations\BelongsTo;

class PlanOrder extends Model
{
    protected $fillable = [
        'user_id', 'plan_code', 'amount', 'status', 'note', 'decided_at',
        'gateway', 'gateway_ref', 'gateway_order_id', 'gateway_url', 'gateway_status',
        'payment_channel', 'payment_pin_fails', 'payment_locked_until', 'paid_at',
    ];

    protected $casts = [
        'decided_at' => 'datetime',
        'paid_at' => 'datetime',
        'payment_locked_until' => 'datetime',
    ];

    public function user(): BelongsTo
    {
        return $this->belongsTo(User::class);
    }
}
