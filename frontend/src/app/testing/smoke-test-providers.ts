// Test-only providers for rendering application components without a real backend or Auth0.
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { provideRouter } from '@angular/router';
import { provideTranslateService } from '@ngx-translate/core';
import { AuthService as Auth0Service } from '@auth0/auth0-angular';
import { MAT_DIALOG_DATA, MatDialogRef } from '@angular/material/dialog';
import { of } from 'rxjs';

export const smokeTestProviders = () => [
  provideHttpClient(),
  provideHttpClientTesting(),
  provideRouter([]),
  provideTranslateService({ lang: 'de', fallbackLang: 'de' }),
  {
    provide: Auth0Service,
    useValue: {
      isAuthenticated$: of(false),
      loginWithRedirect: jasmine.createSpy('loginWithRedirect').and.returnValue(of(undefined)),
      logout: jasmine.createSpy('logout').and.returnValue(of(undefined)),
      getAccessTokenSilently: jasmine.createSpy('getAccessTokenSilently').and.returnValue(of('test-token')),
    },
  },
];

export const testDialogProviders = (data: unknown) => [
  { provide: MAT_DIALOG_DATA, useValue: data },
  {
    provide: MatDialogRef,
    useValue: {
      close: jasmine.createSpy('close'),
      disableClose: false,
      backdropClick: () => of(),
      keydownEvents: () => of(),
    },
  },
];
