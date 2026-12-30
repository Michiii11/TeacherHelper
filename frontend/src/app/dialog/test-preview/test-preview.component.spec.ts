import { smokeTestProviders, testDialogProviders } from '../../testing/smoke-test-providers';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { TestPreviewComponent } from './test-preview.component';

describe('TestPreviewComponent', () => {
  let component: TestPreviewComponent;
  let fixture: ComponentFixture<TestPreviewComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [TestPreviewComponent, NoopAnimationsModule],
      providers: [...smokeTestProviders(), ...testDialogProviders({ schoolId: 'qa-school', testId: '' })]
    })
      .compileComponents();

    fixture = TestBed.createComponent(TestPreviewComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});
