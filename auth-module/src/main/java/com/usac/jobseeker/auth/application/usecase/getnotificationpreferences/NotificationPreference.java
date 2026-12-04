package com.usac.jobseeker.auth.application.usecase.getnotificationpreferences;

/**
 * Una categoría de correo y si está activa. La categoría va como texto porque un módulo no nombra
 * los tipos del dominio de otro (ARCH-04).
 */
public record NotificationPreference(String category, boolean enabled) {}
