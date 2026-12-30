import { TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import { ApiErrorMessageService } from './api-error-message.service';

describe('ApiErrorMessageService', () => {
  let service: ApiErrorMessageService;
  let translate: jasmine.SpyObj<TranslateService>;

  beforeEach(() => {
    translate = jasmine.createSpyObj('TranslateService', ['instant']);
    translate.instant.and.callFake((key: any, params?: any) =>
      params ? key + ':' + params.current + '/' + params.limit : key
    );
    TestBed.configureTestingModule({
      providers: [{ provide: TranslateService, useValue: translate }]
    });
    service = TestBed.inject(ApiErrorMessageService);
  });

  it('localizes a JSON-string limit response from a text request', () => {
    const error = {
      status: 409,
      error: JSON.stringify({ code: 'EXAMPLE_LIMIT_REACHED', current: 50, limit: 50, plan: 'FREE' })
    };
    expect(service.isSubscriptionLimitError(error)).toBeTrue();
    expect(service.getMessage(error, 'fallback')).toBe('subscriptionLimitErrors.exampleLimitReached:50/50');
    expect(translate.instant).toHaveBeenCalledWith(
      'subscriptionLimitErrors.exampleLimitReached',
      jasmine.objectContaining({ current: 50, limit: 50, plan: 'profile.subscription.plans.free' })
    );
  });

  it('still localizes a normal JSON object', () => {
    expect(service.getMessage({ error: { code: 'TEST_LIMIT_REACHED', current: 5, limit: 5 } }, 'fallback'))
      .toBe('subscriptionLimitErrors.testLimitReached:5/5');
  });

  it('preserves ordinary plain text errors', () => {
    expect(service.getMessage({ error: 'Could not save' }, 'fallback')).toBe('Could not save');
  });
});
