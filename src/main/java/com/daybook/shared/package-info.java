/**
 * Cross-cutting utilities (time, errors, DynamoDB, security) shared by every module.
 * Declared as an open module so other modules can use its sub-packages.
 */
@ApplicationModule(type = ApplicationModule.Type.OPEN)
package com.daybook.shared;

import org.springframework.modulith.ApplicationModule;
