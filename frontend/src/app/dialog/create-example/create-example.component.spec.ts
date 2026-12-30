import { smokeTestProviders, testDialogProviders } from '../../testing/smoke-test-providers';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { CreateExampleComponent } from './create-example.component';

describe('CreateExampleComponent', () => {
  let component: CreateExampleComponent;
  let fixture: ComponentFixture<CreateExampleComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [CreateExampleComponent, NoopAnimationsModule],
      providers: [...smokeTestProviders(), ...testDialogProviders({ schoolId: 'qa-school', exampleId: '', folderId: '' })]
    })
      .compileComponents();

    fixture = TestBed.createComponent(CreateExampleComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});
