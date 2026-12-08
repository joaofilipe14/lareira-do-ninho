import { Routes } from '@angular/router';
import { LoginComponent } from './features/auth/login/login.component';
import { ImportarCsvComponent } from './features/transacoes/importar-csv/importar-csv.component';
import { MovimentosComponent } from './features/transacoes/movimentos/movimentos.component';
import { DashboardComponent } from './features/dashboard/dashboard.component';
import { ContasComponent } from './features/contas/contas.component';
import { OrcamentosComponent } from './features/orcamentos/orcamentos.component';
import { authGuard } from './core/auth/auth.guard';

export const routes: Routes = [
  { path: 'login', component: LoginComponent },
  { path: 'dashboard', component: DashboardComponent, canActivate: [authGuard] },
  { path: 'contas', component: ContasComponent, canActivate: [authGuard] },
  { path: 'orcamentos', component: OrcamentosComponent, canActivate: [authGuard] },
  { path: 'importar', component: ImportarCsvComponent, canActivate: [authGuard] },
  { path: 'movimentos', component: MovimentosComponent, canActivate: [authGuard] },
  { path: '', redirectTo: 'dashboard', pathMatch: 'full' },
  { path: '**', redirectTo: 'dashboard' }
];
