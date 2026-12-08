import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthService } from '../../../core/auth/auth.service';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [FormsModule],
  templateUrl: './login.component.html',
  styleUrl: './login.component.scss'
})
export class LoginComponent {
  private auth = inject(AuthService);
  private router = inject(Router);

  email = 'joao@lareiradoninho.local';
  password = '';
  loading = signal(false);
  erro = signal<string | null>(null);

  entrar() {
    this.loading.set(true);
    this.erro.set(null);

    this.auth.login(this.email, this.password).subscribe({
      next: () => this.router.navigate(['/dashboard']),
      error: () => {
        this.erro.set('Email ou password inválidos.');
        this.loading.set(false);
      }
    });
  }
}
