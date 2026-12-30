import { smokeTestProviders } from '../../../testing/smoke-test-providers';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { TestAdvancedSettingsComponent } from './test-advanced-settings.component';

describe('TestAdvancedSettingsComponent', () => {
  let component: TestAdvancedSettingsComponent;
  let fixture: ComponentFixture<TestAdvancedSettingsComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [TestAdvancedSettingsComponent, NoopAnimationsModule],
      providers: [...smokeTestProviders()]
    })
    .compileComponents();

    fixture = TestBed.createComponent(TestAdvancedSettingsComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});
