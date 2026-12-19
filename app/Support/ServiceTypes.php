<?php

namespace App\Support;

class ServiceTypes
{
    /** Options offered by the website booking form; the admin app lets staff pick an alert sound for each. */
    public const BOOKING = [
        'Installation',
        'Uninstallation',
        'Repair',
        'Maintenance',
        'AMC',
        'Microwave Oven Repair',
    ];

    /** Placeholder used by the admin app for enquiries that have no service type. */
    public const NONE = '__none__';
}
