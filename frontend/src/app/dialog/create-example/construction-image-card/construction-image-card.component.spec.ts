import { smokeTestProviders } from '../../../testing/smoke-test-providers';
import { NoopAnimationsModule } from '@angular/platform-browser/animations';
import { ComponentFixture, TestBed } from '@angular/core/testing';

import { ConstructionImageCardComponent } from './construction-image-card.component';

describe('ConstructionImageCardComponent', () => {
  let component: ConstructionImageCardComponent;
  let fixture: ComponentFixture<ConstructionImageCardComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [ConstructionImageCardComponent, NoopAnimationsModule],
      providers: [...smokeTestProviders()]
    })
    .compileComponents();

    fixture = TestBed.createComponent(ConstructionImageCardComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });
});
