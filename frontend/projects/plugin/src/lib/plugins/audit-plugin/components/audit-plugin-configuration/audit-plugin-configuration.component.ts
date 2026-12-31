/*
 * Copyright 2026 Ritense BV, the Netherlands.
 *
 * Licensed under EUPL, Version 1.2 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import {Component, EventEmitter, Input, OnDestroy, OnInit, Output} from '@angular/core';
import {PluginConfigurationComponent, PluginConfigurationData} from '@valtimo/plugin';
import {BehaviorSubject, combineLatest, Observable, Subscription, take} from 'rxjs';
import {AuditPluginConfig} from '../../models';

interface AuditPluginFormValue {
  configurationId: string;
  configurationTitle: string;
}

@Component({
  standalone: false,
  selector: 'valtimo-audit-plugin-configuration',
  templateUrl: './audit-plugin-configuration.component.html',
  styleUrls: ['./audit-plugin-configuration.component.scss'],
})
export class AuditPluginConfigurationComponent
  implements PluginConfigurationComponent, OnInit, OnDestroy
{
  @Input() save$!: Observable<void>;
  @Input() disabled$!: Observable<boolean>;
  @Input() pluginId!: string;
  @Input() prefillConfiguration$!: Observable<AuditPluginConfig>;
  @Output() valid: EventEmitter<boolean> = new EventEmitter<boolean>();
  @Output() configuration: EventEmitter<PluginConfigurationData> =
    new EventEmitter<PluginConfigurationData>();

  readonly outboxEnvVars: string[] = [
    'VALTIMO_OUTBOX_ENABLED=true',
    'SPRING_RABBITMQ_HOST',
    'SPRING_RABBITMQ_PORT',
    'SPRING_RABBITMQ_USERNAME',
    'SPRING_RABBITMQ_PASSWORD',
  ];

  private saveSubscription!: Subscription;
  private prefillSubscription!: Subscription;
  private readonly formValue$ = new BehaviorSubject<AuditPluginFormValue | null>(null);
  private readonly active$ = new BehaviorSubject<boolean>(true);
  private readonly valid$ = new BehaviorSubject<boolean>(false);

  ngOnInit(): void {
    this.prefillSubscription = this.prefillConfiguration$?.subscribe(prefill => {
      if (prefill && prefill.active !== undefined) {
        this.active$.next(prefill.active);
      }
    });
    this.openSaveSubscription();
  }

  ngOnDestroy(): void {
    this.saveSubscription?.unsubscribe();
    this.prefillSubscription?.unsubscribe();
  }

  isActive(prefill: AuditPluginConfig | null): boolean {
    return prefill?.active ?? true;
  }

  activeChange(active: boolean): void {
    this.active$.next(active);
  }

  formValueChange(formValue: AuditPluginFormValue): void {
    this.formValue$.next(formValue);
    const valid = !!formValue.configurationTitle;
    this.valid$.next(valid);
    this.valid.emit(valid);
  }

  private openSaveSubscription(): void {
    this.saveSubscription = this.save$?.subscribe(() => {
      combineLatest([this.formValue$, this.active$, this.valid$])
        .pipe(take(1))
        .subscribe(([formValue, active, valid]) => {
          if (valid && formValue) {
            const configuration: AuditPluginConfig = {
              configurationId: formValue.configurationId,
              configurationTitle: formValue.configurationTitle,
              active,
            };
            this.configuration.emit(configuration);
          }
        });
    });
  }
}
