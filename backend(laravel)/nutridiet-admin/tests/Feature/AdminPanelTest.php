<?php

namespace Tests\Feature;

use Tests\TestCase;

class AdminPanelTest extends TestCase
{
    public function test_home_redirects_to_admin_dashboard(): void
    {
        $this->get('/')->assertRedirect('/admin');
    }

    public function test_admin_login_page_is_accessible(): void
    {
        $this->get('/admin/login')
            ->assertOk()
            ->assertSee('NutriDiet Admin');
    }
}
