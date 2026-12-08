import { Injectable, inject, signal, computed } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { tap } from 'rxjs';

export interface LoginResponse {
  token: string;
  id: number;
  nome: string;
  email: string;
  agregadoId: number;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private http = inject(HttpClient);
  private router = inject(Router);

  private readonly TOKEN_KEY = 'lareira_jwt';
  private readonly USER_KEY = 'lareira_user';

  token = signal<string | null>(localStorage.getItem(this.TOKEN_KEY));
  user = signal<Omit<LoginResponse, 'token'> | null>(this.lerUtilizadorGuardado());
  isAuthenticated = computed(() => !!this.token());

  login(email: string, password: string) {
    return this.http.post<LoginResponse>('/api/auth/login', { email, password }).pipe(
      tap((res) => {
        localStorage.setItem(this.TOKEN_KEY, res.token);
        const { token, ...userData } = res;
        localStorage.setItem(this.USER_KEY, JSON.stringify(userData));
        this.token.set(token);
        this.user.set(userData);
      })
    );
  }

  logout() {
    localStorage.removeItem(this.TOKEN_KEY);
    localStorage.removeItem(this.USER_KEY);
    this.token.set(null);
    this.user.set(null);
    this.router.navigate(['/login']);
  }

  private lerUtilizadorGuardado() {
    const raw = localStorage.getItem(this.USER_KEY);
    return raw ? JSON.parse(raw) : null;
  }
}
