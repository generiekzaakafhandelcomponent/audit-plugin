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

import {PluginSpecification} from '@valtimo/plugin';
import {AuditPluginConfigurationComponent} from './components/audit-plugin-configuration/audit-plugin-configuration.component';
import {AUDIT_PLUGIN_LOGO_BASE64} from './assets';

const auditPluginSpecification: PluginSpecification = {
  pluginId: 'audit',
  pluginConfigurationComponent: AuditPluginConfigurationComponent,
  pluginLogoBase64: AUDIT_PLUGIN_LOGO_BASE64,
  functionConfigurationComponents: {},
  pluginTranslations: {
    nl: {
      title: 'Audit',
      description: 'Verstuurt per verzoek aan de API een auditgebeurtenis naar de Valtimo-outbox.',
      configurationTitle: 'Configuratienaam',
      active: 'Actief',
      activeOn: 'Aan',
      activeOff: 'Uit',
      outboxHelp: 'Controleer de volgende omgevingsvariabelen:',
    },
    en: {
      title: 'Audit',
      description: 'Sends an audit event to the Valtimo outbox for each API request.',
      configurationTitle: 'Configuration name',
      active: 'Active',
      activeOn: 'On',
      activeOff: 'Off',
      outboxHelp: 'Check the following environment variables:',
    },
  },
};

export {auditPluginSpecification};
