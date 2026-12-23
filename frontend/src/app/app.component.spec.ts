import { TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { TranslateModule } from '@ngx-translate/core';
import { of } from 'rxjs';
import { AppComponent } from './app.component';
import { AuthService } from './service/auth.service';
import { HttpService } from './service/http.service';
import { ThemeService } from './service/theme.service';
import { LanguageService } from './service/language.service';

describe('AppComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [AppComponent, NoopAnimationsModule, TranslateModule.forRoot()],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { loggedIn$: of(false) } },
        { provide: HttpService, useValue: { getServer: () => of({}) } },
        { provide: ThemeService, useValue: { init: () => {} } },
        { provide: LanguageService, useValue: { init: () => {} } },
      ],
    }).compileComponents();
  });

  it('creates the application', () => {
    const fixture = TestBed.createComponent(AppComponent);
    expect(fixture.componentInstance).toBeTruthy();
  });

  it('removes the loading state once the server responds', () => {
    const fixture = TestBed.createComponent(AppComponent);
    fixture.componentInstance.ngOnInit();
    expect(fixture.componentInstance.isLoading).toBeFalse();
  });

  it('does not show authenticated navigation to a guest', () => {
    const fixture = TestBed.createComponent(AppComponent);
    const app = fixture.componentInstance;
    app.currentUrl = '/profile';
    expect(app.showNavigation).toBeFalse();
    expect(app.showFooter).toBeFalse();
  });
});
